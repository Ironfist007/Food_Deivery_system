# Razorpay Integration Setup Guide

## 1. Get your API keys

1. Sign up at https://dashboard.razorpay.com
2. Go to **Settings → API Keys → Generate Test Key**
3. Copy `Key ID` (starts with `rzp_test_`) and `Key Secret`

## 2. Configure the project

Edit `.env` in the project root:

```env
RAZORPAY_KEY_ID=rzp_test_xxxxxxxxxxxxxxxx
RAZORPAY_KEY_SECRET=xxxxxxxxxxxxxxxxxxxxxxxx
RAZORPAY_WEBHOOK_SECRET=your_webhook_secret_here
```

Edit `frontend/.env.local` (create this file):

```env
VITE_API_URL=http://localhost:8080
VITE_RAZORPAY_KEY_ID=rzp_test_xxxxxxxxxxxxxxxx
```

> **Important:** `VITE_RAZORPAY_KEY_ID` is the public key — safe to put in frontend.
> Never put `RAZORPAY_KEY_SECRET` in the frontend.

## 3. Switch from mock to real Razorpay

In `services/payment-service/src/main/resources/application.yml`:

```yaml
payment:
  mock-gateway: false   # ← change this from true to false
```

Or set it at runtime without rebuilding:

```bash
# In docker-compose.yml, add to payment-service environment:
PAYMENT_MOCK_GATEWAY: "false"
```

## 4. Set up the webhook (for Docker/local testing use ngrok)

Razorpay needs to reach your webhook endpoint. In local development:

```powershell
# Install ngrok: https://ngrok.com/download
# Expose your gateway port
ngrok http 8080
# You'll get a URL like: https://abc123.ngrok.io
```

Then in **Razorpay Dashboard → Settings → Webhooks → Add new webhook**:

| Field   | Value                                          |
|---------|------------------------------------------------|
| URL     | `https://abc123.ngrok.io/api/payments/webhook` |
| Secret  | Same value as `RAZORPAY_WEBHOOK_SECRET` in .env |
| Events  | Check **payment.captured**                     |

## 5. Full payment flow with Razorpay

```
1. Customer places order (POST /api/orders)
      ↓
2. Kafka: orders.created → inventory.checked
      ↓
3. PaymentConsumer calls Razorpay API: POST /v1/orders
   → Gets back razorpay_order_id (e.g. order_Pxxxxxx)
   → Saves to payments.gateway_order_id
   → Sets status = PENDING_USER
      ↓
4. Frontend polls GET /api/payments/order/{id}
   → Sees status=PENDING_USER + gatewayOrderId set
   → Automatically opens Razorpay Checkout JS popup
      ↓
5. Customer pays (UPI / card / netbanking / wallet)
      ↓
6. Razorpay fires webhook: POST /api/payments/webhook
   → Backend verifies HMAC-SHA256 signature
   → Finds payment by gatewayOrderId
   → Sets status = COMPLETED, saves gatewayPaymentId
   → Publishes payment.completed to Kafka
      ↓
7. Delivery chain starts automatically
   (driver assigned → out for delivery → delivered)
```

## 6. Test card numbers (test mode only)

| Card number         | Result   |
|---------------------|----------|
| 4111 1111 1111 1111 | Success  |
| 5267 3181 8797 5449 | Success  |
| 4000 0000 0000 0002 | Declined |

CVV: any 3 digits | Expiry: any future date | OTP: `1234` for test mode

## 7. Test UPI

In Razorpay test mode, use UPI ID: `success@razorpay`

## 8. Verify it's working

```powershell
# Check payment status after placing an order
$login = Invoke-RestMethod -Uri "http://localhost:8080/api/users/login" `
  -Method POST -ContentType "application/json" `
  -Body '{"email":"arjun@example.com","password":"password123"}'

$token = $login.data.token

# Should show status=PENDING_USER and a gatewayOrderId starting with "order_"
Invoke-RestMethod -Uri "http://localhost:8080/api/payments/order/1" `
  -Headers @{ Authorization = "Bearer $token" } | ConvertTo-Json
```

## 9. Switching back to mock mode

Set `payment.mock-gateway: true` in `application.yml` or remove Razorpay keys from `.env`.
Mock mode works without any Razorpay account — useful for CI and demos.
