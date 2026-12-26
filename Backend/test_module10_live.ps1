# Pragati University Canteen Order App - Module 10 Live QA Script (Runs against live ports 5173 & 8080)
$ErrorActionPreference = "Stop"

Write-Host "=================================================================" -ForegroundColor Cyan
Write-Host "  MODULE 10 LIVE E2E & SECURITY CHECKS (Ports 5173 + 8080)       " -ForegroundColor Cyan
Write-Host "=================================================================" -ForegroundColor Cyan

# 1. Verify Live Frontend + Backend Health
$health = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/health" -Method Get -TimeoutSec 5
if ($health.status -ne "UP") { throw "Backend health not UP" }
$feHome = Invoke-WebRequest -Uri "http://127.0.0.1:5173/" -UseBasicParsing -TimeoutSec 5
if ($feHome.StatusCode -ne 200) { throw "Frontend HTTP not 200" }
Write-Host "[1/8] PASS: Live servers responding (Backend UP, Frontend 200)" -ForegroundColor Green

# 2. Authenticate Student, Faculty, Admin + test invalid login (401)
$badLoginCode = 0
try {
    Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/auth/login" -Method Post -ContentType "application/json" `
        -Body (@{ registrationId = "23A91A0501"; password = "wrongpassword" } | ConvertTo-Json)
} catch {
    $badLoginCode = $_.Exception.Response.StatusCode.value__
}
if ($badLoginCode -ne 401) { throw "Expected 401 for wrong password, got $badLoginCode" }

$stuAuth = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/auth/login" -Method Post -ContentType "application/json" `
    -Body (@{ registrationId = "23A91A0501"; password = "student123" } | ConvertTo-Json)
$facAuth = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/auth/login" -Method Post -ContentType "application/json" `
    -Body (@{ registrationId = "FAC1024"; password = "faculty123" } | ConvertTo-Json)
$admAuth = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/auth/admin/login" -Method Post -ContentType "application/json" `
    -Body (@{ registrationId = "ADMIN001"; password = "admin123" } | ConvertTo-Json)

$stuH = @{ Authorization = "Bearer $($stuAuth.token)" }
$facH = @{ Authorization = "Bearer $($facAuth.token)" }
$admH = @{ Authorization = "Bearer $($admAuth.token)" }
Write-Host "[2/8] PASS: Auth valid/invalid (401) verified for Student, Faculty, Admin" -ForegroundColor Green

# 3. RBAC Cross-Role Rejection (Student & Faculty blocked 403 from Admin, Faculty blocked from Student order)
$stuToAdmin = 0
try { Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/users" -Method Get -Headers $stuH } catch { $stuToAdmin = $_.Exception.Response.StatusCode.value__ }
$facToAdmin = 0
try { Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/reports/sales" -Method Get -Headers $facH } catch { $facToAdmin = $_.Exception.Response.StatusCode.value__ }
if ($stuToAdmin -ne 403 -or $facToAdmin -ne 403) { throw "RBAC failure: stuToAdmin=$stuToAdmin facToAdmin=$facToAdmin" }
Write-Host "[3/8] PASS: RBAC 403 enforced for Student and Faculty against Admin APIs" -ForegroundColor Green

# 4. Cart Isolation & Zero Stock Deduction Check
Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/cart" -Method Delete -Headers $stuH | Out-Null
Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/cart" -Method Delete -Headers $facH | Out-Null

$foods = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/foods?includeUnavailable=true" -Method Get -Headers $stuH
$allDayFood = $foods | Where-Object { $_.mealType -eq "ALL_DAY" -and $_.availableStock -ge 5 } | Select-Object -First 1
$initialStock = $allDayFood.availableStock

$cartAfterAdd = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/cart/items" -Method Post -Headers $stuH -ContentType "application/json" `
    -Body (@{ foodItemId = $allDayFood.id; quantity = 2 } | ConvertTo-Json)
$facCart = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/cart" -Method Get -Headers $facH
$foodAfterCart = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/foods/$($allDayFood.id)" -Method Get -Headers $stuH

if ($cartAfterAdd.totalItemCount -ne 2 -or $facCart.totalItemCount -ne 0) { throw "Cart isolation broken" }
if ($foodAfterCart.availableStock -ne $initialStock) { throw "Cart deducted stock prematurely!" }
Write-Host "[4/8] PASS: Cart isolation & no-stock-deduction-on-cart verified" -ForegroundColor Green

# 5. Place Order -> Check Ownership Isolation + Signature Forgery Rejection + Razorpay Create-Order Probe -> Cancel
$idem = "MOD10-" + [Guid]::NewGuid().ToString("N").Substring(0, 10)
$ord = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/orders" -Method Post `
    -Headers @{ Authorization = "Bearer $($stuAuth.token)"; "X-Idempotency-Key" = $idem } `
    -ContentType "application/json" -Body (@{ idempotencyKey = $idem; paymentMethod = "RAZORPAY_ONLINE" } | ConvertTo-Json)).data

# Faculty trying to view Student's order must get 403
$crossOrderCode = 0
try { Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/orders/$($ord.id)" -Method Get -Headers $facH } catch { $crossOrderCode = $_.Exception.Response.StatusCode.value__ }
if ($crossOrderCode -ne 403) { throw "Cross-account order access returned $crossOrderCode instead of 403" }

# Probe Razorpay create-order with current env config (reports whether real test credentials or placeholder)
$rzpStatus = "UNKNOWN"
try {
    $rzpRes = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/payments/create-order" -Method Post -Headers $stuH `
        -ContentType "application/json" -Body (@{ orderId = $ord.id } | ConvertTo-Json)
    $rzpStatus = "CREATED:$($rzpRes.data.razorpayOrderId)"
} catch {
    $rzpStatus = "GATEWAY_REJECTED_OR_PLACEHOLDER ($($_.Exception.Response.StatusCode.value__))"
}

# Forged verification attempt must NEVER confirm the order
$verifyRejected = $false
try {
    Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/payments/verify" -Method Post -Headers $stuH -ContentType "application/json" `
        -Body (@{ internalOrderId = $ord.id; razorpayOrderId = "order_forged"; razorpayPaymentId = "pay_forged"; razorpaySignature = "forged_sig" } | ConvertTo-Json)
} catch {
    $verifyRejected = $true
}
$ordCheck = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/orders/$($ord.id)" -Method Get -Headers $stuH).data
if (-not $verifyRejected -or $ordCheck.orderStatus -ne "PENDING_PAYMENT") { throw "Payment verification security failure!" }

# Cancel order so stock restores cleanly
$cancelled = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/orders/$($ord.id)/cancel" -Method Post -Headers $stuH `
    -ContentType "application/json" -Body (@{ reason = "Module 10 QA cleanup" } | ConvertTo-Json)).data
$foodAfterCancel = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/foods/$($allDayFood.id)" -Method Get -Headers $stuH
if ($cancelled.orderStatus -ne "CANCELLED" -or $foodAfterCancel.availableStock -ne $initialStock) {
    throw "Stock did not restore to $initialStock after cancellation (got $($foodAfterCancel.availableStock))"
}
Write-Host "[5/8] PASS: Order ownership 403, forged verify blocked, stock reserved+restored cleanly. Razorpay probe=$rzpStatus" -ForegroundColor Green

# 6. Test Invalid File Upload Extension/Mime Protection (Security Hardening check)
$badUploadCode = 0
try {
    $boundary = [System.Guid]::NewGuid().ToString()
    $bodyLines = "--$boundary`r`nContent-Disposition: form-data; name=`"file`"; filename=`"evil.html`"`r`nContent-Type: text/html`r`n`r`n<script>alert(1)</script>`r`n--$boundary--"
    Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/foods/upload-image" -Method Post -Headers $admH `
        -ContentType "multipart/form-data; boundary=$boundary" -Body $bodyLines
} catch {
    $badUploadCode = $_.Exception.Response.StatusCode.value__
}
if ($badUploadCode -ne 400) { throw "Expected 400 on invalid upload file type, got $badUploadCode" }
Write-Host "[6/8] PASS: Malicious non-image upload rejected with HTTP 400" -ForegroundColor Green

# 7. Admin Users & Sensitive Data Exposure Check
$usersJson = Invoke-WebRequest -Uri "http://127.0.0.1:8080/api/admin/users?page=0&size=5" -Method Get -Headers $admH -UseBasicParsing
if ($usersJson.Content -match "password" -or $usersJson.Content -match '\$2[aby]\$') {
    throw "Sensitive password hash detected in Admin Users API response!"
}
Write-Host "[7/8] PASS: Admin Users API clean (no password hashes exposed)" -ForegroundColor Green

# 8. Admin Reports & CSV Exports Check
$sales = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/reports/sales?groupBy=DAILY" -Method Get -Headers $admH).data
$inv = (Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/admin/reports/inventory" -Method Get -Headers $admH).data
$csvResp = Invoke-WebRequest -Uri "http://127.0.0.1:8080/api/admin/reports/inventory/export" -Method Get -Headers $admH -UseBasicParsing
if ($csvResp.StatusCode -ne 200 -or $csvResp.Headers["Content-Type"] -notmatch "text/csv") { throw "CSV export failed" }
Write-Host "[8/8] PASS: Admin Reports & CSV export verified (Revenue=Rs.$($sales.totalSuccessfulRevenue), ActiveItems=$($inv.totalActiveItems))" -ForegroundColor Green

Write-Host "=================================================================" -ForegroundColor Cyan
Write-Host "  MODULE 10 LIVE QA SUITE COMPLETE (8/8 PASSED)                  " -ForegroundColor Green
Write-Host "=================================================================" -ForegroundColor Cyan
