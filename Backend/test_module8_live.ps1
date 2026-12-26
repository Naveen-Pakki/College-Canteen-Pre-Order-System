# Pragati University Canteen Order App - Module 8 Live Verification Script
$ErrorActionPreference = "Continue"

Write-Host "=================================================================" -ForegroundColor Cyan
Write-Host "  MODULE 8 LIVE INTEGRATION TEST (Reports, Analytics & CSV)      " -ForegroundColor Cyan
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

$bootOut = 'Backend\target\live_mod8_out.log'
$bootErr = 'Backend\target\live_mod8_err.log'

Write-Host "[1/11] Starting Spring Boot application..." -ForegroundColor Yellow
$appProcess = Start-Process -FilePath $javaExe `
    -ArgumentList "-jar", $jarPath, "--server.port=8080", "--spring.profiles.active=dev" `
    -RedirectStandardOutput $bootOut `
    -RedirectStandardError $bootErr `
    -PassThru

Write-Host "[2/11] Probing http://127.0.0.1:8080/api/health..." -ForegroundColor Yellow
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
    Write-Host "`n[3/11] Verifying unauthenticated access to /api/admin/reports/* returns 401..." -ForegroundColor Yellow
    foreach ($ep in @("/api/admin/reports/sales", "/api/admin/reports/orders", "/api/admin/reports/popular-foods", "/api/admin/reports/category-performance", "/api/admin/reports/inventory", "/api/admin/reports/sales/export")) {
        try {
            Invoke-RestMethod -Uri "http://127.0.0.1:8080$ep" -Method Get -ErrorAction Stop | Out-Null
            throw "Expected 401 on $ep"
        } catch {
            $code = [int]$_.Exception.Response.StatusCode
            Assert-True ($code -eq 401) "Expected 401 on $ep, got $code"
        }
    }
    Write-Host "Unauthenticated requests rejected with HTTP 401." -ForegroundColor Green

    # 4. Authenticate Student, Faculty, Admin
    Write-Host "`n[4/11] Authenticating Student, Faculty, and Admin..." -ForegroundColor Yellow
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

    # 5. Verify Student & Faculty blocked with 403
    Write-Host "`n[5/11] Verifying Student & Faculty receive HTTP 403 on all Report endpoints..." -ForegroundColor Yellow
    foreach ($hdr in @($studentHeaders, $facultyHeaders)) {
        foreach ($ep in @("/api/admin/reports/sales", "/api/admin/reports/orders", "/api/admin/reports/popular-foods", "/api/admin/reports/category-performance", "/api/admin/reports/inventory")) {
            try {
                Invoke-RestMethod -Uri "http://127.0.0.1:8080$ep" -Method Get -Headers $hdr -ErrorAction Stop | Out-Null
                throw "Expected 403 on $ep"
            } catch {
                $code = [int]$_.Exception.Response.StatusCode
                Assert-True ($code -eq 403) "Expected 403 on $ep, got $code"
            }
        }
    }
    Write-Host "Student and Faculty rejected with HTTP 403." -ForegroundColor Green

    # 6. Sales Reports (DAILY, WEEKLY, MONTHLY) + Cross-check with MySQL
    Write-Host "`n[6/11] Testing GET /api/admin/reports/sales (DAILY, WEEKLY, MONTHLY)..." -ForegroundColor Yellow
    $salesDaily = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/reports/sales?groupBy=DAILY" -Method Get -Headers $adminHeaders
    $salesWeekly = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/reports/sales?groupBy=WEEKLY" -Method Get -Headers $adminHeaders
    $salesMonthly = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/reports/sales?groupBy=MONTHLY" -Method Get -Headers $adminHeaders

    Assert-True ($salesDaily.data.groupBy -eq "DAILY") "Expected DAILY grouping"
    Assert-True ($salesWeekly.data.groupBy -eq "WEEKLY") "Expected WEEKLY grouping"
    Assert-True ($salesMonthly.data.groupBy -eq "MONTHLY") "Expected MONTHLY grouping"
    Assert-True ($salesDaily.data.totalSuccessfulRevenue -eq $salesWeekly.data.totalSuccessfulRevenue) "Weekly total must match daily total"

    # Cross-check default 30-day window AND wider date range directly against MySQL captured payments
    $rangeStart = $salesDaily.data.startDate
    $rangeEndExclusive = ([DateTime]::Parse($salesDaily.data.endDate)).AddDays(1).ToString("yyyy-MM-dd")
    $dbRevWindowStr = (& "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" -N -B -u root -pNaveen@9705 -e "SELECT COALESCE(SUM(p.amount), 0) FROM pragati_canteen.payments p WHERE p.id IN (SELECT MIN(p2.id) FROM pragati_canteen.payments p2 JOIN pragati_canteen.orders o ON p2.order_id = o.id WHERE p2.payment_status='SUCCESS' AND p2.captured_at IS NOT NULL AND p2.captured_at >= '$rangeStart' AND p2.captured_at < '$rangeEndExclusive' AND o.payment_status='SUCCESS' AND o.order_status NOT IN ('CANCELLED','PAYMENT_FAILED','EXPIRED') GROUP BY p2.order_id);").Trim()
    $dbRevWindow = [decimal]$dbRevWindowStr
    Assert-True ([decimal]$salesDaily.data.totalSuccessfulRevenue -eq $dbRevWindow) "Reported 30d revenue ($($salesDaily.data.totalSuccessfulRevenue)) != MySQL 30d revenue ($dbRevWindow)"

    # Also test wide custom range covering 2026-11-01 to 2026-12-10
    $salesWide = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/reports/sales?startDate=2026-11-01&endDate=2026-12-10&groupBy=MONTHLY" -Method Get -Headers $adminHeaders
    $dbRevAllStr = (& "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" -N -B -u root -pNaveen@9705 -e "SELECT COALESCE(SUM(p.amount), 0) FROM pragati_canteen.payments p WHERE p.id IN (SELECT MIN(p2.id) FROM pragati_canteen.payments p2 JOIN pragati_canteen.orders o ON p2.order_id = o.id WHERE p2.payment_status='SUCCESS' AND p2.captured_at IS NOT NULL AND o.payment_status='SUCCESS' AND o.order_status NOT IN ('CANCELLED','PAYMENT_FAILED','EXPIRED') GROUP BY p2.order_id);").Trim()
    Assert-True ([decimal]$salesWide.data.totalSuccessfulRevenue -eq [decimal]$dbRevAllStr) "Reported wide revenue ($($salesWide.data.totalSuccessfulRevenue)) != MySQL total ($dbRevAllStr)"

    Write-Host "Sales Report verified -> 30dRevenue=Rs.$($salesDaily.data.totalSuccessfulRevenue) (MySQL Rs.$dbRevWindow), WideMonthlyRevenue=Rs.$($salesWide.data.totalSuccessfulRevenue) (MySQL Rs.$dbRevAllStr), CapturedPayments=$($salesWide.data.totalCapturedPayments), AOV=Rs.$($salesWide.data.averageOrderValue)" -ForegroundColor Green

    # 7. Order Reports
    Write-Host "`n[7/11] Testing GET /api/admin/reports/orders..." -ForegroundColor Yellow
    $orderRep = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/reports/orders?page=0&size=5" -Method Get -Headers $adminHeaders
    Assert-True ($orderRep.data.totalOrders -ge 1) "Expected orders in order report"
    Assert-True ($null -ne $orderRep.data.ordersByOrderStatus) "Expected ordersByOrderStatus"
    Assert-True ($null -ne $orderRep.data.ordersByPaymentStatus) "Expected ordersByPaymentStatus"
    Write-Host "Order Report verified -> TotalOrders=$($orderRep.data.totalOrders), Completed=$($orderRep.data.completedOrders), Cancelled=$($orderRep.data.cancelledOrders), DailyBuckets=$($orderRep.data.dailyOrderCounts.Count)" -ForegroundColor Green

    # 8. Popular Food Items & Category Performance
    Write-Host "`n[8/11] Testing GET /api/admin/reports/popular-foods and /category-performance..." -ForegroundColor Yellow
    $popQty = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/reports/popular-foods?sortBy=quantity&limit=10" -Method Get -Headers $adminHeaders
    $popRev = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/reports/popular-foods?sortBy=revenue&limit=10" -Method Get -Headers $adminHeaders
    $catPerf = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/reports/category-performance" -Method Get -Headers $adminHeaders
    Write-Host "Popular Foods -> Items=$($popQty.data.items.Count), UnitsSold=$($popQty.data.totalUnitsSold); Category Performance -> Categories=$($catPerf.data.categories.Count), TotalSales=Rs.$($catPerf.data.totalSalesAmount)" -ForegroundColor Green

    # 9. Inventory Report
    Write-Host "`n[9/11] Testing GET /api/admin/reports/inventory..." -ForegroundColor Yellow
    $invRep = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/reports/inventory?threshold=10" -Method Get -Headers $adminHeaders
    Assert-True ($invRep.data.totalActiveItems -ge 1) "Expected active food items"
    Write-Host "Inventory Report -> Active=$($invRep.data.totalActiveItems), UnitsAvailable=$($invRep.data.totalStockUnitsAvailable), LowStock=$($invRep.data.lowStockCount), AuditCount=$($invRep.data.totalStockAdjustmentsCount)" -ForegroundColor Green

    # 10. CSV Export Endpoints + Parameter Validation (400)
    Write-Host "`n[10/11] Testing CSV export downloads and parameter validation..." -ForegroundColor Yellow
    foreach ($csvEp in @("/api/admin/reports/sales/export", "/api/admin/reports/orders/export", "/api/admin/reports/popular-foods/export", "/api/admin/reports/inventory/export")) {
        $csvRes = Invoke-WebRequest -Uri "http://127.0.0.1:8080$csvEp" -Method Get -Headers $adminHeaders -UseBasicParsing
        Assert-True ($csvRes.StatusCode -eq 200) "Expected 200 on $csvEp"
        Assert-True ($csvRes.Headers["Content-Type"] -match "text/csv") "Expected text/csv on $csvEp"
        Assert-True ($csvRes.Content.Length -gt 10) "Expected non-empty CSV on $csvEp"
    }

    try {
        Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/reports/sales?startDate=2026-12-20&endDate=2026-12-01" -Method Get -Headers $adminHeaders -ErrorAction Stop | Out-Null
        throw "Expected 400 on invalid date range"
    } catch {
        Assert-True ([int]$_.Exception.Response.StatusCode -eq 400) "Expected 400 on invalid date range"
    }
    try {
        Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/reports/sales?groupBy=HOURLY" -Method Get -Headers $adminHeaders -ErrorAction Stop | Out-Null
        throw "Expected 400 on invalid groupBy"
    } catch {
        Assert-True ([int]$_.Exception.Response.StatusCode -eq 400) "Expected 400 on invalid groupBy"
    }
    Write-Host "All 4 CSV exports & parameter validations passed." -ForegroundColor Green

    # 11. Regression Check on Modules 1-7
    Write-Host "`n[11/11] Verifying existing Modules 1-7 endpoints remain functional..." -ForegroundColor Yellow
    $dashSum = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/dashboard/summary" -Method Get -Headers $adminHeaders
    Assert-True ($dashSum.status -eq "SUCCESS") "Dashboard summary regression failed"
    $foodsRes = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/foods" -Method Get -Headers $studentHeaders
    Assert-True ($foodsRes.Count -ge 1) "Food browse regression failed"

    Write-Host "`n=================================================================" -ForegroundColor Green
    Write-Host "  ALL MODULE 8 LIVE INTEGRATION CHECKS PASSED 100%!             " -ForegroundColor Green
    Write-Host "=================================================================" -ForegroundColor Green
}
finally {
    Write-Host "`nStopping Spring Boot process (PID: $($appProcess.Id))..." -ForegroundColor Yellow
    if ($appProcess -and -not $appProcess.HasExited) {
        Stop-Process -Id $appProcess.Id -Force
        Start-Sleep -Seconds 2
    }
}
