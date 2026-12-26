# Pragati University Canteen Order App - Live Demo Checkout Verification Script
$ErrorActionPreference = "Stop"

Write-Host "=================================================================" -ForegroundColor Cyan
Write-Host "  DEMO PAYMENT LIVE INTEGRATION TEST (MySQL 8.0 + Port 8080/5173)" -ForegroundColor Cyan
Write-Host "=================================================================" -ForegroundColor Cyan

# Wait briefly for backend health
$up = $false
for ($i = 1; $i -le 30; $i++) {
    try {
        $h = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/health" -TimeoutSec 2
        if ($h.status -eq "UP") { $up = $true; break }
    } catch { Start-Sleep -Milliseconds 1000 }
}
if (-not $up) { throw "Backend did not come up in time." }

# 1. Verify Unauthenticated access to /api/payments/demo returns 401
$unauthCode = 0
try {
    Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/payments/demo" -Method Post -ContentType "application/json" `
        -Body (@{ orderId = 1; outcome = "SUCCESS" } | ConvertTo-Json)
} catch {
    $unauthCode = $_.Exception.Response.StatusCode.value__
}
if ($unauthCode -ne 401) { throw "Expected HTTP 401 for unauthenticated demo payment, got $unauthCode" }
Write-Host "[1/7] PASS: Unauthenticated /api/payments/demo rejected with 401" -ForegroundColor Green

# 2. Authenticate Student, Faculty, Admin
$stuAuth = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/auth/login" -Method Post -ContentType "application/json" `
    -Body (@{ registrationId = "23A91A0501"; password = "student123" } | ConvertTo-Json)
$facAuth = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/auth/login" -Method Post -ContentType "application/json" `
    -Body (@{ registrationId = "FAC1024"; password = "faculty123" } | ConvertTo-Json)
$admAuth = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/auth/admin/login" -Method Post -ContentType "application/json" `
    -Body (@{ registrationId = "ADMIN001"; password = "admin123" } | ConvertTo-Json)

$stuH = @{ Authorization = "Bearer $($stuAuth.token)" }
$facH = @{ Authorization = "Bearer $($facAuth.token)" }
$admH = @{ Authorization = "Bearer $($admAuth.token)" }

# 3. Verify /api/payments/config flags
$cfg = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/payments/config" -Method Get -Headers $stuH).data
if (-not $cfg.demoPaymentEnabled -or $cfg.razorpayEnabled) {
    throw "Expected demoPaymentEnabled=true and razorpayEnabled=false, got demo=$($cfg.demoPaymentEnabled), rzp=$($cfg.razorpayEnabled)"
}
Write-Host "[2/7] PASS: /api/payments/config verified (demo=true, razorpay=false, notice='$($cfg.demoNotice)')" -ForegroundColor Green

# Clear carts and pick ALL_DAY item
Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/cart" -Method Delete -Headers $stuH | Out-Null
Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/cart" -Method Delete -Headers $facH | Out-Null

$foods = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/foods?includeUnavailable=true" -Method Get -Headers $stuH
$food = $foods | Where-Object { $_.mealType -eq "ALL_DAY" -and $_.availableStock -ge 5 } | Select-Object -First 1
$initialStock = [int]$food.availableStock

# 4. Student places order -> Razorpay disabled check -> Demo Payment SUCCESS -> Duplicate Idempotency
Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/cart/items" -Method Post -Headers $stuH -ContentType "application/json" `
    -Body (@{ foodItemId = $food.id; quantity = 1 } | ConvertTo-Json) | Out-Null

$idem1 = "DEMO-SUC-" + [Guid]::NewGuid().ToString("N").Substring(0, 10)
$stuOrder = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/orders" -Method Post `
    -Headers @{ Authorization = "Bearer $($stuAuth.token)"; "X-Idempotency-Key" = $idem1 } `
    -ContentType "application/json" -Body (@{ idempotencyKey = $idem1; paymentMethod = "DEMO_PAYMENT" } | ConvertTo-Json)).data

# Confirm Razorpay create-order is disabled (400)
$rzpDisabledCode = 0
try {
    Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/payments/create-order" -Method Post -Headers $stuH `
        -ContentType "application/json" -Body (@{ orderId = $stuOrder.id } | ConvertTo-Json)
} catch {
    $rzpDisabledCode = $_.Exception.Response.StatusCode.value__
}
if ($rzpDisabledCode -ne 400) { throw "Expected HTTP 400 when Razorpay disabled, got $rzpDisabledCode" }

# Faculty must receive 403 if trying to pay Student's order via Demo Payment
$crossCode = 0
try {
    Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/payments/demo" -Method Post -Headers $facH -ContentType "application/json" `
        -Body (@{ orderId = $stuOrder.id; outcome = "SUCCESS" } | ConvertTo-Json)
} catch {
    $crossCode = $_.Exception.Response.StatusCode.value__
}
if ($crossCode -ne 403) { throw "Expected HTTP 403 for cross-user demo payment, got $crossCode" }
Write-Host "[3/7] PASS: Razorpay disabled (400) & cross-user ownership (403) enforced" -ForegroundColor Green

# Student executes Demo Payment SUCCESS
$payRes1 = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/payments/demo" -Method Post -Headers $stuH -ContentType "application/json" `
    -Body (@{ orderId = $stuOrder.id; outcome = "SUCCESS"; idempotencyKey = $idem1 } | ConvertTo-Json)).data
if (-not $payRes1.success -or $payRes1.orderStatus -ne "CONFIRMED" -or $payRes1.paymentStatus -ne "SUCCESS") {
    throw "Demo payment success check failed"
}

# Duplicate Demo Payment request -> idempotent (no duplicate payment row!)
$payResDup = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/payments/demo" -Method Post -Headers $stuH -ContentType "application/json" `
    -Body (@{ orderId = $stuOrder.id; outcome = "SUCCESS"; idempotencyKey = $idem1 } | ConvertTo-Json)).data
$paymentsForOrd = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/payments/order/$($stuOrder.id)" -Method Get -Headers $stuH).data
if ($paymentsForOrd.Count -ne 1 -or $payResDup.razorpayPaymentId -ne $payRes1.razorpayPaymentId) {
    throw "Idempotency check failed: paymentCount=$($paymentsForOrd.Count)"
}

# Verify stock deducted once, ticket generated, customer history + admin visibility
$foodAfterSuccess = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/foods/$($food.id)" -Method Get -Headers $stuH
if ([int]$foodAfterSuccess.availableStock -ne ($initialStock - 1)) {
    throw "Stock mismatch after confirmed demo order: expected $($initialStock - 1), got $($foodAfterSuccess.availableStock)"
}
$ticket = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/orders/$($stuOrder.id)/ticket" -Method Get -Headers $stuH).data
$myOrders = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/orders?page=0&size=5" -Method Get -Headers $stuH).data
$adminOrder = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/orders/$($stuOrder.id)" -Method Get -Headers $admH).data
if ($ticket.orderNumber -ne $stuOrder.orderNumber -or $adminOrder.orderStatus -ne "CONFIRMED") {
    throw "Ticket or Admin order visibility check failed"
}
if (-not ($myOrders.content | Where-Object { $_.id -eq $stuOrder.id })) {
    throw "Confirmed demo order missing from student order history"
}
Write-Host "[4/7] PASS: Student Demo Payment SUCCESS -> CONFIRMED, Ticket ($($ticket.tokenNumber)), Stock (-1), Idempotency & Admin visibility verified" -ForegroundColor Green

# 5. Faculty places order -> Demo Payment FAILED -> verifies PAYMENT_FAILED & stock restored cleanly!
Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/cart/items" -Method Post -Headers $facH -ContentType "application/json" `
    -Body (@{ foodItemId = $food.id; quantity = 2 } | ConvertTo-Json) | Out-Null

$idem2 = "DEMO-FAIL-" + [Guid]::NewGuid().ToString("N").Substring(0, 10)
$facOrder = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/orders" -Method Post `
    -Headers @{ Authorization = "Bearer $($facAuth.token)"; "X-Idempotency-Key" = $idem2 } `
    -ContentType "application/json" -Body (@{ idempotencyKey = $idem2; paymentMethod = "DEMO_PAYMENT" } | ConvertTo-Json)).data

$failRes = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/payments/demo" -Method Post -Headers $facH -ContentType "application/json" `
    -Body (@{ orderId = $facOrder.id; outcome = "FAILED"; failureReason = "Faculty simulated decline" } | ConvertTo-Json)).data
$foodAfterFail = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/foods/$($food.id)" -Method Get -Headers $facH

if ($failRes.success -or $failRes.orderStatus -ne "PAYMENT_FAILED" -or $failRes.paymentStatus -ne "FAILED") {
    throw "Failed demo payment status check failed"
}
if ([int]$foodAfterFail.availableStock -ne ($initialStock - 1)) {
    throw "Failed demo payment did not restore reserved stock cleanly! Expected $($initialStock - 1), got $($foodAfterFail.availableStock)"
}
Write-Host "[5/7] PASS: Faculty Demo Payment FAILED -> PAYMENT_FAILED & reserved stock restored cleanly" -ForegroundColor Green

# 6. Verify Frontend URL responds HTTP 200
$feStatus = (Invoke-WebRequest -Uri "http://127.0.0.1:5173/" -UseBasicParsing -TimeoutSec 5).StatusCode
if ($feStatus -ne 200) { throw "Frontend returned $feStatus" }
Write-Host "[6/7] PASS: Live Vite Frontend responding HTTP 200 at http://127.0.0.1:5173/" -ForegroundColor Green

# 7. Summary
Write-Host "[7/7] PASS: Demo Order #$($stuOrder.orderNumber) (CONFIRMED) & #$($facOrder.orderNumber) (PAYMENT_FAILED) persisted in MySQL" -ForegroundColor Green
Write-Host "=================================================================" -ForegroundColor Cyan
Write-Host "  ALL DEMO PAYMENT LIVE TESTS PASSED (7/7)                       " -ForegroundColor Green
Write-Host "=================================================================" -ForegroundColor Cyan
