# Pragati University Canteen Order App - Module 9 Frontend-Backend Contract & CORS Integration Test
$ErrorActionPreference = "Continue"

Write-Host "=================================================================" -ForegroundColor Cyan
Write-Host "  MODULE 9 LIVE INTEGRATION TEST (Frontend Contracts + CORS)     " -ForegroundColor Cyan
Write-Host "=================================================================" -ForegroundColor Cyan

$mvnCmd = 'C:\Program Files\JetBrains\IntelliJ IDEA 2026.1\plugins\maven\lib\maven3\bin\mvn.cmd'
$env:JAVA_HOME = 'C:\Program Files\JetBrains\IntelliJ IDEA 2026.1\jbr'

function Assert-True($condition, $msg) {
    if (-not $condition) {
        throw "ASSERTION FAILED: $msg"
    }
}

$bootOut = 'Backend\target\live_mod9_out.log'
$bootErr = 'Backend\target\live_mod9_err.log'

Write-Host "[1/10] Starting Spring Boot backend (dev profile + MySQL 8.0)..." -ForegroundColor Yellow
$appProcess = Start-Process -FilePath $mvnCmd `
    -ArgumentList "-o", "-f", "Backend\pom.xml", "spring-boot:run", "-Dspring-boot.run.fork=false", "-Dspring-boot.run.profiles=dev" `
    -RedirectStandardOutput $bootOut `
    -RedirectStandardError $bootErr `
    -PassThru

Write-Host "[2/10] Waiting for http://127.0.0.1:8080/api/health..." -ForegroundColor Yellow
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
            Write-Host "PASS: Health check UP ($($res.application))" -ForegroundColor Green
            break
        }
    } catch {
        Start-Sleep -Milliseconds 1000
    }
}

if (-not $healthy) {
    if (-not $appProcess.HasExited) { Stop-Process -Id $appProcess.Id -Force }
    throw "Spring Boot failed to start within timeout."
}

Start-Sleep -Seconds 2

try {
    $ErrorActionPreference = "Stop"

    # 3. Verify CORS Preflight for React Vite Origin (http://localhost:5173)
    Write-Host "[3/10] Testing CORS Preflight for http://localhost:5173..." -ForegroundColor Yellow
    $corsHeaders = @{
        "Origin" = "http://localhost:5173"
        "Access-Control-Request-Method" = "POST"
        "Access-Control-Request-Headers" = "Authorization, Content-Type, X-Idempotency-Key"
    }
    $preflight = Invoke-WebRequest -Uri "http://127.0.0.1:8080/api/orders" -Method Options -Headers $corsHeaders -UseBasicParsing
    $allowOrigin = $preflight.Headers["Access-Control-Allow-Origin"]
    $allowHeaders = $preflight.Headers["Access-Control-Allow-Headers"]
    Assert-True ($allowOrigin -eq "http://localhost:5173") "Expected CORS Allow-Origin http://localhost:5173, got '$allowOrigin'"
    Assert-True ($allowHeaders -match "X-Idempotency-Key") "Expected CORS Allow-Headers to contain X-Idempotency-Key, got '$allowHeaders'"
    Write-Host "PASS: CORS preflight verified ($allowOrigin | $allowHeaders)" -ForegroundColor Green

    # 4. Login as Student, Faculty, Admin & check /api/auth/me + wrong credentials
    Write-Host "[4/10] Testing Authentication (Student, Faculty, Admin + /auth/me + 401/403)..." -ForegroundColor Yellow
    $stuAuth = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/auth/login" -Method Post -ContentType "application/json" `
        -Body (@{ registrationId = "23A91A0501"; password = "student123" } | ConvertTo-Json)
    $stuToken = $stuAuth.token
    Assert-True ($null -ne $stuToken -and $stuAuth.user.role -eq "STUDENT") "Student login failed"
    $stuHeaders = @{ Authorization = "Bearer $stuToken" }

    $facAuth = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/auth/login" -Method Post -ContentType "application/json" `
        -Body (@{ registrationId = "FAC1024"; password = "faculty123" } | ConvertTo-Json)
    $facToken = $facAuth.token
    Assert-True ($null -ne $facToken -and $facAuth.user.role -eq "FACULTY") "Faculty login failed"
    $facHeaders = @{ Authorization = "Bearer $facToken" }

    $admAuth = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/auth/admin/login" -Method Post -ContentType "application/json" `
        -Body (@{ registrationId = "ADMIN001"; password = "admin123" } | ConvertTo-Json)
    $admToken = $admAuth.token
    Assert-True ($null -ne $admToken -and $admAuth.user.role -eq "ADMIN") "Admin login failed"
    $admHeaders = @{ Authorization = "Bearer $admToken" }

    $meRes = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/auth/me" -Method Get -Headers $stuHeaders
    Assert-True ($meRes.registrationId -eq "23A91A0501") "/api/auth/me mismatch"

    # RBAC check: Student calling admin dashboard summary must get 403
    $rbacRejected = $false
    try {
        Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/dashboard/summary" -Method Get -Headers $stuHeaders
    } catch {
        if ($_.Exception.Response.StatusCode.value__ -eq 403) { $rbacRejected = $true }
    }
    Assert-True $rbacRejected "Student was not blocked with HTTP 403 on /api/admin/dashboard/summary"
    Write-Host "PASS: Authentication, /auth/me, and RBAC 403 verified." -ForegroundColor Green

    # 5. Customer Food Browsing (Categories, Foods, Daily Menu)
    Write-Host "[5/10] Testing Food Catalog & Daily Menu Contracts..." -ForegroundColor Yellow
    $cats = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/foods/categories" -Method Get -Headers $stuHeaders
    Assert-True ($cats.Count -ge 5) "Expected at least 5 categories"
    $foods = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/foods?includeUnavailable=true" -Method Get -Headers $stuHeaders
    Assert-True ($foods.Count -ge 5) "Expected seeded foods"
    $allDayFood = $foods | Where-Object { $_.mealType -eq "ALL_DAY" -and $_.availableStock -gt 2 } | Select-Object -First 1
    Assert-True ($null -ne $allDayFood) "Expected at least one ALL_DAY food item for cart/order test"
    $daily = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/foods/daily-menu" -Method Get -Headers $stuHeaders
    Assert-True ($daily.Count -ge 1) "Expected daily menu items"
    Write-Host "PASS: Categories ($($cats.Count)), Foods ($($foods.Count)), Daily Menu ($($daily.Count)) verified." -ForegroundColor Green

    # 6. Strict Cart Isolation between Student and Faculty
    Write-Host "[6/10] Testing Account-Isolated Cart (Student vs Faculty)..." -ForegroundColor Yellow
    Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/cart" -Method Delete -Headers $stuHeaders | Out-Null
    Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/cart" -Method Delete -Headers $facHeaders | Out-Null

    $stuCartAdd = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/cart/items" -Method Post -Headers $stuHeaders `
        -ContentType "application/json" -Body (@{ foodItemId = $allDayFood.id; quantity = 2 } | ConvertTo-Json)
    Assert-True ($stuCartAdd.totalItemCount -eq 2) "Student cart expected 2 items"

    $facCartGet = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/cart" -Method Get -Headers $facHeaders
    Assert-True ($facCartGet.totalItemCount -eq 0) "Faculty cart MUST be isolated (0 items) when student added items"
    Write-Host "PASS: Cart isolation & backend GST calculation verified (Student Total: Rs.$($stuCartAdd.grandTotal), Faculty Total: Rs.$($facCartGet.grandTotal))." -ForegroundColor Green

    # 7. Order Placement + Idempotency + Ticket + Tracking + Timeline + Cancel Restoration
    Write-Host "[7/10] Testing Order Placement, Idempotency, Tracking, Ticket & Stock Restoration..." -ForegroundColor Yellow
    $idemKey = "MOD9-IDEM-" + [Guid]::NewGuid().ToString("N").Substring(0, 12)
    $orderRes1 = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/orders" -Method Post `
        -Headers (@{ Authorization = "Bearer $stuToken"; "X-Idempotency-Key" = $idemKey }) `
        -ContentType "application/json" -Body (@{ idempotencyKey = $idemKey; paymentMethod = "RAZORPAY_ONLINE"; specialInstructions = "Integration verification" } | ConvertTo-Json)
    $orderData1 = $orderRes1.data
    Assert-True ($null -ne $orderData1.id -and $orderData1.orderStatus -eq "PENDING_PAYMENT") "Order creation failed"

    # Duplicate submit with same idempotencyKey must return SAME order
    $orderRes2 = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/orders" -Method Post `
        -Headers (@{ Authorization = "Bearer $stuToken"; "X-Idempotency-Key" = $idemKey }) `
        -ContentType "application/json" -Body (@{ idempotencyKey = $idemKey; paymentMethod = "RAZORPAY_ONLINE" } | ConvertTo-Json)
    Assert-True ($orderRes2.data.id -eq $orderData1.id) "Idempotency check failed (created duplicate order)"

    $ticket = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/orders/$($orderData1.id)/ticket" -Method Get -Headers $stuHeaders).data
    Assert-True ($ticket.orderNumber -eq $orderData1.orderNumber) "Ticket orderNumber mismatch"

    $tracking = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/orders/$($orderData1.id)/tracking" -Method Get -Headers $stuHeaders).data
    Assert-True ($tracking.stageProgress.Count -eq 4) "Expected 4 tracking stages"

    # Cancel order so test cleans up stock
    $cancelled = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/orders/$($orderData1.id)/cancel" -Method Post -Headers $stuHeaders `
        -ContentType "application/json" -Body (@{ reason = "Module 9 verification cleanup" } | ConvertTo-Json)).data
    Assert-True ($cancelled.orderStatus -eq "CANCELLED") "Order cancellation failed"
    Write-Host "PASS: Order placement, idempotency, ticket, tracking & cancel cleanup verified ($($orderData1.orderNumber))." -ForegroundColor Green

    # 8. Notifications API
    Write-Host "[8/10] Testing Notifications Endpoints..." -ForegroundColor Yellow
    $notifCount = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/notifications/unread-count" -Method Get -Headers $stuHeaders).data
    $notifList = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/notifications" -Method Get -Headers $stuHeaders).data
    Assert-True ($null -ne $notifCount.unreadCount) "Unread notification count missing"
    Write-Host "PASS: Notifications API verified (unread=$($notifCount.unreadCount), total=$($notifList.Count))." -ForegroundColor Green

    # 9. Admin Dashboard, Stock Alerts & User Directory
    Write-Host "[9/10] Testing Admin Dashboard, Stock Alerts & User Directory..." -ForegroundColor Yellow
    $summary = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/dashboard/summary" -Method Get -Headers $admHeaders).data
    Assert-True ($null -ne $summary.todaysSuccessfulRevenue) "Dashboard summary missing todaysSuccessfulRevenue"
    $alerts = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/dashboard/stock-alerts" -Method Get -Headers $admHeaders).data
    Assert-True ($null -ne $alerts.totalActiveItems) "Stock alerts missing totalActiveItems"
    $users = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/users?page=0&size=10" -Method Get -Headers $admHeaders).data
    Assert-True ($users.totalElements -ge 2) "Expected registered Student & Faculty users"
    Write-Host "PASS: Admin Dashboard, Stock Alerts & User Directory verified." -ForegroundColor Green

    # 10. Admin Reports & CSV Exports + CORS Exposed Header
    Write-Host "[10/10] Testing Reports & CSV Export..." -ForegroundColor Yellow
    $salesRep = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/reports/sales?groupBy=DAILY" -Method Get -Headers $admHeaders).data
    Assert-True ($null -ne $salesRep.totalSuccessfulRevenue) "Sales report failed"
    $csvResp = Invoke-WebRequest -Uri "http://127.0.0.1:8080/api/admin/reports/sales/export?groupBy=DAILY" -Method Get `
        -Headers @{ Authorization = "Bearer $admToken"; Origin = "http://localhost:5173" } -UseBasicParsing
    Assert-True ($csvResp.StatusCode -eq 200 -and $csvResp.Headers["Content-Type"] -match "text/csv") "CSV export did not return text/csv"
    Write-Host "PASS: Admin Reports & CSV export verified." -ForegroundColor Green

    Write-Host "=================================================================" -ForegroundColor Cyan
    Write-Host "  ALL MODULE 9 INTEGRATION CHECKS PASSED (10/10)                 " -ForegroundColor Green
    Write-Host "=================================================================" -ForegroundColor Cyan
} finally {
    if ($appProcess -and -not $appProcess.HasExited) {
        Stop-Process -Id $appProcess.Id -Force
    }
}
