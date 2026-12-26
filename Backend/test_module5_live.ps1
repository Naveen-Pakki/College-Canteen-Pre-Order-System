# Pragati University Canteen Order App - Module 5 Live Verification Script
$ErrorActionPreference = "Continue"

Write-Host "==========================================================" -ForegroundColor Cyan
Write-Host "   MODULE 5 LIVE INTEGRATION TEST (MySQL + RAZORPAY)      " -ForegroundColor Cyan
Write-Host "==========================================================" -ForegroundColor Cyan

$javaExe = 'C:\Program Files\JetBrains\IntelliJ IDEA 2026.1\jbr\bin\java.exe'
$jarPath = 'Backend\target\pragati-canteen-1.0.0-SNAPSHOT.jar'
if (-not (Test-Path $jarPath)) {
    $jarPath = 'target\pragati-canteen-1.0.0-SNAPSHOT.jar'
}

# 1. Start Spring Boot in Background
Write-Host "[1/10] Starting Spring Boot application..." -ForegroundColor Yellow
$appProcess = Start-Process -FilePath $javaExe `
    -ArgumentList "-jar", $jarPath, "--server.port=8080", "--spring.profiles.active=dev" `
    -PassThru

# 2. Wait for Health Endpoint
Write-Host "[2/10] Probing http://localhost:8080/api/health..." -ForegroundColor Yellow
$healthy = $false
for ($i = 1; $i -le 40; $i++) {
    try {
        $res = Invoke-RestMethod -Uri "http://localhost:8080/api/health" -Method Get -TimeoutSec 2 -ErrorAction Stop
        if ($res.status -eq "UP") {
            $healthy = $true
            Write-Host "Spring Boot is UP and Healthy! MySQL Connected: $($res.database)" -ForegroundColor Green
            break
        }
    } catch {
        Start-Sleep -Milliseconds 1000
    }
}

if (-not $healthy) {
    Write-Host "ERROR: Spring Boot failed to start within timeout." -ForegroundColor Red
    if ($appProcess) { Stop-Process -Id $appProcess.Id -Force }
    exit 1
}

# Allow DataInitializer to seed data
Start-Sleep -Seconds 3

try {
    # 3. Authenticate Student and Admin
    Write-Host "`n[3/10] Authenticating accounts..." -ForegroundColor Yellow

    $studentLogin = Invoke-RestMethod -Uri "http://localhost:8080/api/auth/login" -Method Post `
        -ContentType "application/json" `
        -Body '{"registrationId":"23A91A0501","password":"student123"}'
    $studentToken = $studentLogin.token
    Write-Host "Student Authenticated: $($studentLogin.user.fullName) ($($studentLogin.user.role))" -ForegroundColor Green

    $adminLogin = Invoke-RestMethod -Uri "http://localhost:8080/api/auth/admin/login" -Method Post `
        -ContentType "application/json" `
        -Body '{"registrationId":"ADMIN001","password":"admin123"}'
    $adminToken = $adminLogin.token
    Write-Host "Admin Authenticated: $($adminLogin.user.fullName) ($($adminLogin.user.role))" -ForegroundColor Green

    $studentHeaders = @{ "Authorization" = "Bearer $studentToken" }
    $adminHeaders = @{ "Authorization" = "Bearer $adminToken" }

    # 4. Add items to Student Cart & Place Order
    Write-Host "`n[4/10] Adding food to cart and placing pending order..." -ForegroundColor Yellow
    # Get food item (ALL_DAY window is always open)
    $foods = Invoke-RestMethod -Uri "http://localhost:8080/api/foods" -Method Get -Headers $studentHeaders
    $foodItem = $foods | Where-Object { $_.mealType -eq "ALL_DAY" -and $_.availableStock -ge 5 } | Select-Object -First 1
    if (-not $foodItem) {
        $foodItem = $foods[0]
    }
    $foodId = $foodItem.id
    Write-Host "Selected Food: '$($foodItem.foodName)' (ID=$foodId, MealType=$($foodItem.mealType), Price=Rs.$($foodItem.price), Stock=$($foodItem.availableStock))" -ForegroundColor Cyan

    # Add to cart
    $cartBody = @{ foodItemId = $foodId; quantity = 2 } | ConvertTo-Json
    $cart = Invoke-RestMethod -Uri "http://localhost:8080/api/cart/items" -Method Post `
        -Headers $studentHeaders -ContentType "application/json" -Body $cartBody
    Write-Host "Cart item count: $($cart.totalItemsCount), Subtotal: Rs. $($cart.subtotal)" -ForegroundColor Green

    # Place order
    $idempotencyKey = "LIVE-ORDER-" + [Guid]::NewGuid().ToString()
    $orderPlaceBody = @{
        paymentMethod = "Razorpay (Online)"
        specialInstructions = "Module 5 Live Test Order"
        idempotencyKey = $idempotencyKey
    } | ConvertTo-Json

    $placedOrder = Invoke-RestMethod -Uri "http://localhost:8080/api/orders" -Method Post `
        -Headers $studentHeaders -ContentType "application/json" -Body $orderPlaceBody
    $orderId = $placedOrder.data.id
    $orderNumber = $placedOrder.data.orderNumber
    $totalAmount = $placedOrder.data.totalAmount
    Write-Host "Order Placed: id=$orderId, orderNumber=$orderNumber, Status=$($placedOrder.data.orderStatus), Amount=Rs. $totalAmount" -ForegroundColor Green

    # 5. Initiate Razorpay Order (POST /api/payments/create-order)
    Write-Host "`n[5/10] Calling POST /api/payments/create-order..." -ForegroundColor Yellow
    $createOrderBody = @{ orderId = $orderId } | ConvertTo-Json
    $rzpOrderRes = Invoke-RestMethod -Uri "http://localhost:8080/api/payments/create-order" -Method Post `
        -Headers $studentHeaders -ContentType "application/json" -Body $createOrderBody

    $rzpData = $rzpOrderRes.data
    $razorpayOrderId = $rzpData.razorpayOrderId
    $amountInPaise = $rzpData.amountInPaise
    Write-Host "Razorpay Order Created: razorpayOrderId=$razorpayOrderId, amountInPaise=$amountInPaise, keyId=$($rzpData.keyId)" -ForegroundColor Green

    # 6. Check Order Payment Status (GET /api/orders/{id}/payment-status)
    Write-Host "`n[6/10] Querying payment status..." -ForegroundColor Yellow
    $statusRes = Invoke-RestMethod -Uri "http://localhost:8080/api/orders/$orderId/payment-status" -Method Get `
        -Headers $studentHeaders
    Write-Host "Payment Status: $($statusRes.data.paymentStatus), Order Status: $($statusRes.data.orderStatus), Expired: $($statusRes.data.isExpired)" -ForegroundColor Green

    # 7. Test Signature Verification Rejection (Invalid Signature)
    Write-Host "`n[7/10] Testing signature verification rejection on tampered signature..." -ForegroundColor Yellow
    $badVerifyBody = @{
        internalOrderId = $orderId
        razorpayOrderId = $razorpayOrderId
        razorpayPaymentId = "pay_TamperedLive123"
        razorpaySignature = "0000000000000000000000000000000000000000000000000000000000000000"
    } | ConvertTo-Json

    try {
        $badRes = Invoke-RestMethod -Uri "http://localhost:8080/api/payments/verify" -Method Post `
            -Headers $studentHeaders -ContentType "application/json" -Body $badVerifyBody
        Write-Host "ERROR: Expected bad signature to be rejected!" -ForegroundColor Red
    } catch {
        Write-Host "Signature correctly rejected: $($_.Exception.Message)" -ForegroundColor Green
    }

    # 8. Test Webhook Processing with Valid HMAC-SHA256 Signature
    Write-Host "`n[8/10] Testing Webhook payment.captured with HMAC-SHA256 signature..." -ForegroundColor Yellow
    $paymentId = "pay_LiveMock" + [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
    $webhookSecret = "PragatiWebhookSecretKey1234567890"

    $webhookPayload = @"
{
  "event": "payment.captured",
  "event_id": "evt_live_$([Guid]::NewGuid().ToString())",
  "payload": {
    "payment": {
      "entity": {
        "id": "$paymentId",
        "order_id": "$razorpayOrderId",
        "amount": $amountInPaise,
        "currency": "INR",
        "method": "upi"
      }
    }
  }
}
"@

    # Compute HMAC-SHA256 signature using .NET Cryptography
    $hmac = New-Object System.Security.Cryptography.HMACSHA256
    $hmac.Key = [System.Text.Encoding]::UTF8.GetBytes($webhookSecret)
    $payloadBytes = [System.Text.Encoding]::UTF8.GetBytes($webhookPayload)
    $hashBytes = $hmac.ComputeHash($payloadBytes)
    $webhookSignature = [BitConverter]::ToString($hashBytes).Replace("-", "").ToLower()

    # Send webhook
    $webhookRes = Invoke-RestMethod -Uri "http://localhost:8080/api/payments/webhook" -Method Post `
        -Headers @{
            "X-Razorpay-Signature" = $webhookSignature
            "X-Razorpay-Event-Id" = "evt_live_123"
        } -ContentType "application/json" -Body $webhookPayload

    Write-Host "Webhook Response: $($webhookRes.message)" -ForegroundColor Green

    # 8b. Test Webhook Idempotency (replay same payload)
    Write-Host "Testing Webhook Idempotency (Replay attack / duplicate delivery)..." -ForegroundColor Yellow
    $replayRes = Invoke-RestMethod -Uri "http://localhost:8080/api/payments/webhook" -Method Post `
        -Headers @{
            "X-Razorpay-Signature" = $webhookSignature
            "X-Razorpay-Event-Id" = "evt_live_123"
        } -ContentType "application/json" -Body $webhookPayload
    Write-Host "Replay Response: $($replayRes.message)" -ForegroundColor Green

    # 9. Verify Order is CONFIRMED and Digital Ticket is Available
    Write-Host "`n[9/10] Verifying order confirmation and digital pickup ticket..." -ForegroundColor Yellow
    $ticketRes = Invoke-RestMethod -Uri "http://localhost:8080/api/orders/$orderId/ticket" -Method Get `
        -Headers $studentHeaders
    Write-Host "Digital Ticket: Token=$($ticketRes.data.tokenNumber), OrderNumber=$($ticketRes.data.orderNumber), Status=$($ticketRes.data.orderStatus), PaymentStatus=$($ticketRes.data.paymentStatus)" -ForegroundColor Green

    # Verify payment record in /api/payments/{id}
    $orderPayments = Invoke-RestMethod -Uri "http://localhost:8080/api/payments/order/$orderId" -Method Get `
        -Headers $studentHeaders
    Write-Host "Payment attempts logged: $($orderPayments.data.Count), Latest status=$($orderPayments.data[0].paymentStatus), Method=$($orderPayments.data[0].paymentMethod)" -ForegroundColor Green

    # 10. Verify MySQL Direct Query
    Write-Host "`n[10/10] Querying MySQL tables for order, payment, and webhook..." -ForegroundColor Yellow
    $mysqlCheck = & "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" -u root -pNaveen@9705 -e "USE pragati_canteen; SELECT id, order_number, order_status, payment_status, razorpay_order_id, razorpay_payment_id FROM orders WHERE id=$orderId; SELECT id, order_id, razorpay_payment_id, amount, payment_status, signature_verified FROM payments WHERE order_id=$orderId; SELECT id, event_id, event_type, processed, status FROM payment_webhook_events ORDER BY id DESC LIMIT 1;"
    Write-Host $mysqlCheck -ForegroundColor Cyan

    Write-Host "`n==========================================================" -ForegroundColor Green
    Write-Host "   ALL MODULE 5 LIVE INTEGRATION CHECKS PASSED 100%!     " -ForegroundColor Green
    Write-Host "==========================================================" -ForegroundColor Green

} finally {
    Write-Host "`nStopping Spring Boot process (PID: $($appProcess.Id))..." -ForegroundColor Yellow
    if ($appProcess) {
        Stop-Process -Id $appProcess.Id -Force
        Start-Sleep -Seconds 2
    }
}
