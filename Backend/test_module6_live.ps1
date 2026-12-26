# Pragati University Canteen Order App - Module 6 Live Verification Script
$ErrorActionPreference = "Continue"

Write-Host "=================================================================" -ForegroundColor Cyan
Write-Host "  MODULE 6 LIVE INTEGRATION TEST (Tracking, History, Notifs)     " -ForegroundColor Cyan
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

# 1. Start Spring Boot in Background
Write-Host "[1/11] Starting Spring Boot application..." -ForegroundColor Yellow
$bootOut = 'Backend\target\live_mod6_out.log'
$bootErr = 'Backend\target\live_mod6_err.log'
$appProcess = Start-Process -FilePath $javaExe `
    -ArgumentList "-jar", $jarPath, "--server.port=8080", "--spring.profiles.active=dev" `
    -RedirectStandardOutput $bootOut `
    -RedirectStandardError $bootErr `
    -PassThru

# 2. Wait for Health Endpoint
Write-Host "[2/11] Probing http://127.0.0.1:8080/api/health..." -ForegroundColor Yellow
$healthy = $false
for ($i = 1; $i -le 45; $i++) {
    if ($appProcess.HasExited) {
        Write-Host "ERROR: Spring Boot process exited prematurely with code $($appProcess.ExitCode)." -ForegroundColor Red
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
    if (Test-Path $bootOut) { Get-Content $bootOut -Tail 40 }
    if (Test-Path $bootErr) { Get-Content $bootErr -Tail 40 }
    exit 1
}

Start-Sleep -Seconds 3

try {
    # 3. Verify Unauthenticated Access -> 401
    Write-Host "`n[3/11] Verifying unauthenticated access to /api/notifications returns 401..." -ForegroundColor Yellow
    try {
        Invoke-RestMethod -Uri "http://localhost:8080/api/notifications" -Method Get -ErrorAction Stop | Out-Null
        throw "Expected 401 for unauthenticated request"
    } catch {
        $code = [int]$_.Exception.Response.StatusCode
        Assert-True ($code -eq 401) "Expected 401, got $code"
        Write-Host "Unauthenticated request correctly rejected with HTTP 401." -ForegroundColor Green
    }

    # 4. Authenticate Student, Faculty, and Admin
    Write-Host "`n[4/11] Authenticating Student, Faculty, and Admin..." -ForegroundColor Yellow
    $studentLogin = Invoke-RestMethod -Uri "http://localhost:8080/api/auth/login" -Method Post `
        -ContentType "application/json" -Body '{"registrationId":"23A91A0501","password":"student123"}'
    $studentHeaders = @{ "Authorization" = "Bearer $($studentLogin.token)" }

    $facultyLogin = Invoke-RestMethod -Uri "http://localhost:8080/api/auth/login" -Method Post `
        -ContentType "application/json" -Body '{"registrationId":"FAC1024","password":"faculty123"}'
    $facultyHeaders = @{ "Authorization" = "Bearer $($facultyLogin.token)" }

    $adminLogin = Invoke-RestMethod -Uri "http://localhost:8080/api/auth/admin/login" -Method Post `
        -ContentType "application/json" -Body '{"adminId":"ADMIN001","password":"admin123"}'
    $adminHeaders = @{ "Authorization" = "Bearer $($adminLogin.token)" }

    Write-Host "Authenticated Student ($($studentLogin.user.registrationId)), Faculty ($($facultyLogin.user.registrationId)), Admin ($($adminLogin.user.registrationId))" -ForegroundColor Green

    # 5. Student places an order & pays via Razorpay + Webhook
    Write-Host "`n[5/11] Placing Student order and confirming payment via Razorpay test flow..." -ForegroundColor Yellow
    $ErrorActionPreference = "Stop"
    try { Invoke-RestMethod -Uri "http://localhost:8080/api/cart" -Method Delete -Headers $studentHeaders | Out-Null } catch {}

    $foods = Invoke-RestMethod -Uri "http://localhost:8080/api/foods" -Method Get -Headers $studentHeaders
    $foodItem = $foods | Where-Object { $_.mealType -eq "ALL_DAY" -and $_.availableStock -ge 5 } | Select-Object -First 1
    if (-not $foodItem) { $foodItem = $foods[0] }

    Invoke-RestMethod -Uri "http://localhost:8080/api/cart/items" -Method Post -Headers $studentHeaders `
        -ContentType "application/json" -Body (@{ foodItemId = $foodItem.id; quantity = 1 } | ConvertTo-Json) | Out-Null

    $placedOrder = Invoke-RestMethod -Uri "http://localhost:8080/api/orders" -Method Post -Headers $studentHeaders `
        -ContentType "application/json" -Body (@{ paymentMethod = "Razorpay (Online)"; idempotencyKey = "MOD6-" + [Guid]::NewGuid().ToString() } | ConvertTo-Json)
    $orderId = $placedOrder.data.id
    $orderNum = $placedOrder.data.orderNumber

    $rzpOrder = Invoke-RestMethod -Uri "http://localhost:8080/api/payments/create-order" -Method Post -Headers $studentHeaders `
        -ContentType "application/json" -Body (@{ orderId = $orderId } | ConvertTo-Json)
    $rzpOrderId = $rzpOrder.data.razorpayOrderId
    $amountInPaise = $rzpOrder.data.amountInPaise

    # Trigger signed payment.captured webhook
    $paymentId = "pay_Mod6Live" + [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
    $eventId = "evt_mod6_" + [Guid]::NewGuid().ToString()
    $webhookPayload = @"
{
  "event": "payment.captured",
  "event_id": "$eventId",
  "payload": {
    "payment": {
      "entity": {
        "id": "$paymentId",
        "order_id": "$rzpOrderId",
        "amount": $amountInPaise,
        "currency": "INR",
        "method": "upi"
      }
    }
  }
}
"@
    $hmac = New-Object System.Security.Cryptography.HMACSHA256
    $hmac.Key = [System.Text.Encoding]::UTF8.GetBytes("PragatiWebhookSecretKey1234567890")
    $sig = [BitConverter]::ToString($hmac.ComputeHash([System.Text.Encoding]::UTF8.GetBytes($webhookPayload))).Replace("-", "").ToLower()

    Invoke-RestMethod -Uri "http://localhost:8080/api/payments/webhook" -Method Post `
        -Headers @{ "X-Razorpay-Signature" = $sig; "X-Razorpay-Event-Id" = $eventId } `
        -ContentType "application/json" -Body $webhookPayload | Out-Null

    # Send repeated webhook event (different event_id, same payment captured) to test duplicate notification prevention
    $eventId2 = "evt_mod6_dup_" + [Guid]::NewGuid().ToString()
    $webhookPayload2 = $webhookPayload.Replace($eventId, $eventId2)
    $sig2 = [BitConverter]::ToString($hmac.ComputeHash([System.Text.Encoding]::UTF8.GetBytes($webhookPayload2))).Replace("-", "").ToLower()
    Invoke-RestMethod -Uri "http://localhost:8080/api/payments/webhook" -Method Post `
        -Headers @{ "X-Razorpay-Signature" = $sig2; "X-Razorpay-Event-Id" = $eventId2 } `
        -ContentType "application/json" -Body $webhookPayload2 | Out-Null

    Write-Host "Order $orderNum confirmed via webhook (duplicate webhook tested for notification idempotency)." -ForegroundColor Green

    # 6. Verify Student cannot manually update order status -> 403
    Write-Host "`n[6/11] Verifying Student cannot call Admin status update endpoint (403 Forbidden)..." -ForegroundColor Yellow
    try {
        Invoke-RestMethod -Uri "http://localhost:8080/api/admin/orders/$orderId/status" -Method Patch -Headers $studentHeaders `
            -ContentType "application/json" -Body '{"orderStatus":"PREPARING"}' -ErrorAction Stop | Out-Null
        throw "Expected 403 when Student attempts status update"
    } catch {
        $code = [int]$_.Exception.Response.StatusCode
        Assert-True ($code -eq 403) "Expected 403, got $code"
        Write-Host "Student status update rejected with HTTP 403." -ForegroundColor Green
    }

    # 7. Admin progresses status: PREPARING -> READY_FOR_PICKUP -> COMPLETED
    Write-Host "`n[7/11] Admin advancing order lifecycle (PREPARING -> READY_FOR_PICKUP -> COMPLETED)..." -ForegroundColor Yellow
    Invoke-RestMethod -Uri "http://localhost:8080/api/admin/orders/$orderId/status" -Method Patch -Headers $adminHeaders `
        -ContentType "application/json" -Body '{"orderStatus":"PREPARING","adminNote":"Chef started prep"}' | Out-Null
    Invoke-RestMethod -Uri "http://localhost:8080/api/admin/orders/$orderId/status" -Method Patch -Headers $adminHeaders `
        -ContentType "application/json" -Body '{"orderStatus":"READY_FOR_PICKUP","adminNote":"Packed in box"}' | Out-Null
    Invoke-RestMethod -Uri "http://localhost:8080/api/admin/orders/$orderId/status" -Method Patch -Headers $adminHeaders `
        -ContentType "application/json" -Body '{"orderStatus":"COMPLETED","adminNote":"Picked up at counter"}' | Out-Null
    Write-Host "Admin lifecycle updates completed." -ForegroundColor Green

    # 8. Student retrieves tracking & timeline; Faculty is blocked from Student's tracking -> 403
    Write-Host "`n[8/11] Verifying Student tracking & timeline + Faculty isolation (403)..." -ForegroundColor Yellow
    $trackingRes = Invoke-RestMethod -Uri "http://localhost:8080/api/orders/$orderId/tracking" -Method Get -Headers $studentHeaders
    $timelineRes = Invoke-RestMethod -Uri "http://localhost:8080/api/orders/$orderId/timeline" -Method Get -Headers $studentHeaders

    Assert-True ($trackingRes.data.orderNumber -eq $orderNum) "Tracking orderNumber mismatch"
    Assert-True ($timelineRes.data.Count -eq 5) "Expected 5 timeline entries, got $($timelineRes.data.Count)"
    Write-Host "Student tracking verified: Status=$($trackingRes.data.orderStatus), Timeline entries=$($timelineRes.data.Count)" -ForegroundColor Green

    try {
        Invoke-RestMethod -Uri "http://localhost:8080/api/orders/$orderId/tracking" -Method Get -Headers $facultyHeaders -ErrorAction Stop | Out-Null
        throw "Expected 403 when Faculty tracks Student's order"
    } catch {
        $code = [int]$_.Exception.Response.StatusCode
        Assert-True ($code -eq 403) "Expected 403, got $code"
        Write-Host "Cross-user tracking correctly blocked with HTTP 403." -ForegroundColor Green
    }

    # 9. Verify Notifications + Ownership + Read / Read-All
    Write-Host "`n[9/11] Verifying Notification APIs and Ownership Isolation..." -ForegroundColor Yellow
    $allNotifs = Invoke-RestMethod -Uri "http://localhost:8080/api/notifications" -Method Get -Headers $studentHeaders
    $unreadNotifs = Invoke-RestMethod -Uri "http://localhost:8080/api/notifications/unread" -Method Get -Headers $studentHeaders

    $orderNotifs = $allNotifs.data | Where-Object { $_.orderId -eq $orderId }
    Assert-True ($orderNotifs.Count -eq 5) "Expected 5 unique notifications for order $orderId, got $($orderNotifs.Count)"
    $firstNotifId = $orderNotifs[0].id

    # Faculty must not mark Student notification as read
    try {
        Invoke-RestMethod -Uri "http://localhost:8080/api/notifications/$firstNotifId/read" -Method Patch -Headers $facultyHeaders -ErrorAction Stop | Out-Null
        throw "Expected 403 when Faculty reads Student's notification"
    } catch {
        $code = [int]$_.Exception.Response.StatusCode
        Assert-True ($code -eq 403) "Expected 403, got $code"
        Write-Host "Cross-user notification read blocked with HTTP 403." -ForegroundColor Green
    }

    # Student marks single notification as read, then marks all as read
    $markedSingle = Invoke-RestMethod -Uri "http://localhost:8080/api/notifications/$firstNotifId/read" -Method Patch -Headers $studentHeaders
    Assert-True ($markedSingle.data.isRead -eq $true) "Expected notification isRead=true"

    $markedAll = Invoke-RestMethod -Uri "http://localhost:8080/api/notifications/read-all" -Method Patch -Headers $studentHeaders
    $unreadAfter = Invoke-RestMethod -Uri "http://localhost:8080/api/notifications/unread" -Method Get -Headers $studentHeaders
    Assert-True ($unreadAfter.data.Count -eq 0) "Expected 0 unread notifications after read-all"
    Write-Host "Notification mark-read and mark-all-read verified! Marked remaining: $($markedAll.data.updatedCount)" -ForegroundColor Green

    # 10. Faculty places and tracks own order
    Write-Host "`n[10/11] Verifying Faculty order placement & tracking..." -ForegroundColor Yellow
    try { Invoke-RestMethod -Uri "http://localhost:8080/api/cart" -Method Delete -Headers $facultyHeaders | Out-Null } catch {}
    Invoke-RestMethod -Uri "http://localhost:8080/api/cart/items" -Method Post -Headers $facultyHeaders `
        -ContentType "application/json" -Body (@{ foodItemId = $foodItem.id; quantity = 1 } | ConvertTo-Json) | Out-Null
    $facOrder = Invoke-RestMethod -Uri "http://localhost:8080/api/orders" -Method Post -Headers $facultyHeaders `
        -ContentType "application/json" -Body (@{ paymentMethod = "Razorpay (Online)"; idempotencyKey = "FAC-MOD6-" + [Guid]::NewGuid().ToString() } | ConvertTo-Json)
    $facTrack = Invoke-RestMethod -Uri "http://localhost:8080/api/orders/$($facOrder.data.id)/tracking" -Method Get -Headers $facultyHeaders
    Assert-True ($facTrack.data.userRole -eq "FACULTY") "Expected FACULTY role in tracking"
    Write-Host "Faculty order tracking verified: $($facTrack.data.orderNumber) ($($facTrack.data.orderStatus))" -ForegroundColor Green

    # 11. Direct MySQL Table Verification
    Write-Host "`n[11/11] Querying MySQL order_status_history and notifications tables..." -ForegroundColor Yellow
    $mysqlOut = & "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" -u root -pNaveen@9705 -e "USE pragati_canteen; SELECT id, order_id, previous_status, new_status, changed_by, changed_by_role FROM order_status_history WHERE order_id=$orderId ORDER BY id; SELECT id, user_id, order_id, notification_type, is_read FROM notifications WHERE order_id=$orderId ORDER BY id;"
    Write-Host $mysqlOut -ForegroundColor Cyan

    Write-Host "`n=================================================================" -ForegroundColor Green
    Write-Host "  ALL MODULE 6 LIVE INTEGRATION CHECKS PASSED 100%!             " -ForegroundColor Green
    Write-Host "=================================================================" -ForegroundColor Green
}
finally {
    Write-Host "`nStopping Spring Boot process (PID: $($appProcess.Id))..." -ForegroundColor Yellow
    if ($appProcess) {
        Stop-Process -Id $appProcess.Id -Force
        Start-Sleep -Seconds 2
    }
}

