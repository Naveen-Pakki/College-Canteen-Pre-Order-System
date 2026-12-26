# Pragati University Canteen Order App - Module 7 Live Verification Script
$ErrorActionPreference = "Continue"

Write-Host "=================================================================" -ForegroundColor Cyan
Write-Host "  MODULE 7 LIVE INTEGRATION TEST (Admin Dashboard & Management)  " -ForegroundColor Cyan
Write-Host "=================================================================" -ForegroundColor Cyan

$javaExe = 'C:\Program Files\JetBrains\IntelliJ IDEA 2026.1\jbr\bin\java.exe'
$jarPath = 'Backend\target\pragati-canteen-1.0.0-SNAPSHOT.jar'
if (-not (Test-Path $jarPath)) {
    $jarPath = 'target\pragati-canteen-1.0.0-SNAPSHOT.jar'
}

function Assert-True($condition, $msg) {
    if (-not $condition) {
        throw "ASSERTION FAILED: $msg"
    }
}

$bootOut = 'Backend\target\live_mod7_out.log'
$bootErr = 'Backend\target\live_mod7_err.log'

Write-Host "[1/10] Starting Spring Boot application..." -ForegroundColor Yellow
$appProcess = Start-Process -FilePath $javaExe `
    -ArgumentList "-jar", $jarPath, "--server.port=8080", "--spring.profiles.active=dev" `
    -RedirectStandardOutput $bootOut `
    -RedirectStandardError $bootErr `
    -PassThru

Write-Host "[2/10] Probing http://127.0.0.1:8080/api/health..." -ForegroundColor Yellow
$healthy = $false
for ($i = 1; $i -le 45; $i++) {
    if ($appProcess.HasExited) {
        Write-Host "ERROR: Spring Boot exited prematurely with code $($appProcess.ExitCode)." -ForegroundColor Red
        if (Test-Path $bootOut) { Get-Content $bootOut -Tail 40 }
        if (Test-Path $bootErr) { Get-Content $bootErr -Tail 40 }
        exit 1
    }
    try {
        $res = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/health" -Method Get -TimeoutSec 2 -ErrorAction Stop
        if ($res.status -eq "UP") {
            $healthy = $true
            Write-Host "Spring Boot is UP! Application: $($res.application)" -ForegroundColor Green
            break
        }
    } catch {
        Start-Sleep -Milliseconds 1000
    }
}

if (-not $healthy) {
    Write-Host "ERROR: Spring Boot failed to start within timeout." -ForegroundColor Red
    if (-not $appProcess.HasExited) { Stop-Process -Id $appProcess.Id -Force }
    exit 1
}

Start-Sleep -Seconds 3

try {
    $ErrorActionPreference = "Stop"

    # 3. Verify Unauthenticated Access -> 401
    Write-Host "`n[3/10] Verifying unauthenticated requests to /api/admin/dashboard/summary and /api/admin/users return 401..." -ForegroundColor Yellow
    foreach ($ep in @("/api/admin/dashboard/summary", "/api/admin/dashboard/stock-alerts", "/api/admin/users")) {
        try {
            Invoke-RestMethod -Uri "http://127.0.0.1:8080$ep" -Method Get -ErrorAction Stop | Out-Null
            throw "Expected 401 on $ep"
        } catch {
            $code = [int]$_.Exception.Response.StatusCode
            Assert-True ($code -eq 401) "Expected 401 on $ep, got $code"
        }
    }
    Write-Host "Unauthenticated requests correctly rejected with HTTP 401." -ForegroundColor Green

    # 4. Authenticate Student, Faculty, Admin
    Write-Host "`n[4/10] Authenticating Student, Faculty, and Admin..." -ForegroundColor Yellow
    $studentLogin = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/auth/login" -Method Post `
        -ContentType "application/json" -Body '{"registrationId":"23A91A0501","password":"student123"}'
    $studentHeaders = @{ "Authorization" = "Bearer $($studentLogin.token)" }

    $facultyLogin = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/auth/login" -Method Post `
        -ContentType "application/json" -Body '{"registrationId":"FAC1024","password":"faculty123"}'
    $facultyHeaders = @{ "Authorization" = "Bearer $($facultyLogin.token)" }

    $adminLogin = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/auth/admin/login" -Method Post `
        -ContentType "application/json" -Body '{"adminId":"ADMIN001","password":"admin123"}'
    $adminHeaders = @{ "Authorization" = "Bearer $($adminLogin.token)" }

    Write-Host "All 3 roles authenticated." -ForegroundColor Green

    # 5. Verify Student & Faculty rejected with 403 on Module 7 Admin Endpoints
    Write-Host "`n[5/10] Verifying Student & Faculty are rejected with HTTP 403 on all new Admin endpoints..." -ForegroundColor Yellow
    foreach ($hdr in @($studentHeaders, $facultyHeaders)) {
        foreach ($ep in @("/api/admin/dashboard/summary", "/api/admin/dashboard/stock-alerts", "/api/admin/users")) {
            try {
                Invoke-RestMethod -Uri "http://127.0.0.1:8080$ep" -Method Get -Headers $hdr -ErrorAction Stop | Out-Null
                throw "Expected 403 on $ep"
            } catch {
                $code = [int]$_.Exception.Response.StatusCode
                Assert-True ($code -eq 403) "Expected 403 on $ep, got $code"
            }
        }
    }
    Write-Host "Student and Faculty access strictly blocked with HTTP 403." -ForegroundColor Green

    # 6. Admin Dashboard Summary
    Write-Host "`n[6/10] Testing GET /api/admin/dashboard/summary..." -ForegroundColor Yellow
    $summaryRes = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/dashboard/summary?lowStockThreshold=15" -Method Get -Headers $adminHeaders
    $summary = $summaryRes.data
    Assert-True ($summary.timezone -eq "Asia/Kolkata") "Expected Asia/Kolkata timezone"
    Assert-True ($summary.totalRegisteredStudents -ge 1) "Expected registered students >= 1"
    Assert-True ($summary.totalActiveFoodItems -ge 1) "Expected active food items >= 1"
    Write-Host "Dashboard Summary -> TodayOrders=$($summary.totalOrdersToday), Completed=$($summary.completedOrders), RevenueToday=Rs.$($summary.todaysSuccessfulRevenue), TotalRevenue=Rs.$($summary.totalSuccessfulRevenue), Students=$($summary.totalRegisteredStudents), Faculty=$($summary.totalRegisteredFaculty), ActiveFoods=$($summary.totalActiveFoodItems)" -ForegroundColor Green

    # 7. Admin Stock Adjustment + Stock Alerts Audit
    Write-Host "`n[7/10] Testing Admin Stock Update Audit and GET /api/admin/dashboard/stock-alerts..." -ForegroundColor Yellow
    $foodsPage = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/foods?size=5" -Method Get -Headers $adminHeaders
    $sampleFood = $foodsPage.content[0]
    $origStock = $sampleFood.availableStock

    # Adjust stock with audit reason, then restore
    Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/foods/$($sampleFood.id)/stock" -Method Patch -Headers $adminHeaders `
        -ContentType "application/json" -Body (@{ stock = 5; reason = "Module 7 live low-stock alert verification" } | ConvertTo-Json) | Out-Null

    $alertsRes = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/dashboard/stock-alerts?threshold=10" -Method Get -Headers $adminHeaders
    Assert-True ($alertsRes.data.lowStockCount -ge 1) "Expected at least 1 low-stock item"
    Assert-True ($alertsRes.data.recentAdjustments.Count -ge 1) "Expected recent stock audit record"
    Write-Host "Stock Alerts -> TotalActive=$($alertsRes.data.totalActiveItems), LowStock=$($alertsRes.data.lowStockCount), OutOfStock=$($alertsRes.data.outOfStockCount), AuditEntries=$($alertsRes.data.recentAdjustments.Count)" -ForegroundColor Green

    # Restore original stock
    Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/foods/$($sampleFood.id)/stock" -Method Patch -Headers $adminHeaders `
        -ContentType "application/json" -Body (@{ stock = $origStock; reason = "Restore stock after Module 7 live test" } | ConvertTo-Json) | Out-Null

    # 8. Admin Extended Order Filtering, Validation & Order Details
    Write-Host "`n[8/10] Testing GET /api/admin/orders filtering, invalid range 400, and order details..." -ForegroundColor Yellow
    $ordersFiltered = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/orders?registrationId=23A91A0501&paymentStatus=SUCCESS&page=0&size=5" -Method Get -Headers $adminHeaders
    Write-Host "Filtered Admin Orders for 23A91A0501 (SUCCESS): $($ordersFiltered.data.totalElements) order(s)" -ForegroundColor Green

    if ($ordersFiltered.data.content.Count -gt 0) {
        $detailId = $ordersFiltered.data.content[0].id
        $orderDetail = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/orders/$detailId" -Method Get -Headers $adminHeaders
        Assert-True ($null -ne $orderDetail.data.payments) "Expected payments list on admin order detail"
        Write-Host "Admin Order Detail ID=${detailId}: OrderNumber=$($orderDetail.data.orderNumber), PaymentsLogged=$($orderDetail.data.payments.Count)" -ForegroundColor Green
    }

    try {
        Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/orders?startDate=2026-12-20&endDate=2026-12-01" -Method Get -Headers $adminHeaders -ErrorAction Stop | Out-Null
        throw "Expected 400 for invalid date range"
    } catch {
        $code = [int]$_.Exception.Response.StatusCode
        Assert-True ($code -eq 400) "Expected 400 on invalid date range, got $code"
        Write-Host "Invalid date range properly rejected with HTTP 400." -ForegroundColor Green
    }

    # 9. Admin User Management & Password Exclusion
    Write-Host "`n[9/10] Testing GET /api/admin/users and account status toggling..." -ForegroundColor Yellow
    $usersPage = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/users?role=FACULTY&search=FAC1024" -Method Get -Headers $adminHeaders
    Assert-True ($usersPage.data.content.Count -ge 1) "Expected FAC1024 in user search"
    $facUser = $usersPage.data.content[0]
    Assert-True ($null -eq $facUser.password) "Password field MUST NOT be exposed in UserDto"

    $singleUser = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/users/$($facUser.id)" -Method Get -Headers $adminHeaders
    Assert-True ($singleUser.data.registrationId -eq "FAC1024") "Expected FAC1024 details"

    # Toggle deactivate & reactivate safely
    $deact = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/users/$($facUser.id)/status" -Method Patch -Headers $adminHeaders `
        -ContentType "application/json" -Body '{"active":false}'
    Assert-True ($deact.data.active -eq $false) "Expected active=false"
    $react = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/users/$($facUser.id)/status" -Method Patch -Headers $adminHeaders `
        -ContentType "application/json" -Body '{"active":true}'
    Assert-True ($react.data.active -eq $true) "Expected active=true"
    Write-Host "Admin user directory, password exclusion, and active toggle verified." -ForegroundColor Green

    # 10. Regression check on Modules 1-6 + MySQL check
    Write-Host "`n[10/10] Verifying Modules 1-6 APIs & MySQL stock_audit_logs..." -ForegroundColor Yellow
    $foodsRes = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/foods" -Method Get -Headers $studentHeaders
    Assert-True ($foodsRes.Count -ge 1) "Expected active foods"
    $notifRes = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/notifications" -Method Get -Headers $studentHeaders
    Assert-True ($notifRes.status -eq "SUCCESS") "Expected notifications endpoint working"

    $mysqlOut = & "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" -u root -pNaveen@9705 -e "USE pragati_canteen; SELECT id, food_item_id, previous_stock, new_stock, adjusted_by, reason FROM stock_audit_logs ORDER BY id DESC LIMIT 2;"
    Write-Host $mysqlOut -ForegroundColor Cyan

    Write-Host "`n=================================================================" -ForegroundColor Green
    Write-Host "  ALL MODULE 7 LIVE INTEGRATION CHECKS PASSED 100%!             " -ForegroundColor Green
    Write-Host "=================================================================" -ForegroundColor Green
}
finally {
    Write-Host "`nStopping Spring Boot process (PID: $($appProcess.Id))..." -ForegroundColor Yellow
    if ($appProcess -and -not $appProcess.HasExited) {
        Stop-Process -Id $appProcess.Id -Force
        Start-Sleep -Seconds 2
    }
}
