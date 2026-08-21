import React, { useEffect, useState, useCallback, useRef } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { orderApi, paymentApi, deliveryApi } from '../services/api';
import { useAuth } from '../hooks/useAuth';

interface OrderItem { foodName: string; quantity: number; unitPrice: number; subtotal: number; }
interface Order {
  id: number; status: string; totalAmount: number; deliveryFee: number;
  createdAt: string; updatedAt: string; items: OrderItem[];
}
interface Payment {
  id: number; status: string; amount: number; method: string;
  gatewayOrderId?: string; gatewayPaymentId?: string;
  failureReason?: string; retryCount?: number;
}
interface Delivery {
  status: string; driverId?: number; estimatedMinutes?: number; deliveredAt?: string;
}

declare global {
  interface Window { Razorpay: any; }
}

const STATUS_COLOR: Record<string, string> = {
  PENDING: '#f59e0b', INVENTORY_CHECKING: '#3b82f6', PAYMENT_PENDING: '#8b5cf6',
  CONFIRMED: '#10b981', PREPARING: '#f97316', DRIVER_ASSIGNED: '#06b6d4',
  OUT_FOR_DELIVERY: '#6366f1', DELIVERED: '#22c55e', CANCELLED: '#ef4444',
};
const STATUS_LABEL: Record<string, string> = {
  PENDING: '⏳ Pending', INVENTORY_CHECKING: '🔍 Checking stock',
  PAYMENT_PENDING: '💳 Processing payment', CONFIRMED: '✅ Confirmed',
  PREPARING: '👨‍🍳 Preparing', DRIVER_ASSIGNED: '🛵 Driver assigned',
  OUT_FOR_DELIVERY: '🚀 Out for delivery', DELIVERED: '🎉 Delivered',
  CANCELLED: '❌ Cancelled',
};
const STEPS = ['PENDING','INVENTORY_CHECKING','PAYMENT_PENDING','CONFIRMED','DRIVER_ASSIGNED','OUT_FOR_DELIVERY','DELIVERED'];

export default function OrderDetailPage() {
  const { id }    = useParams<{ id: string }>();
  const { user }  = useAuth();
  const navigate  = useNavigate();
  const [order, setOrder]       = useState<Order | null>(null);
  const [payment, setPayment]   = useState<Payment | null>(null);
  const [delivery, setDelivery] = useState<Delivery | null>(null);
  const [rzpLoaded, setRzpLoaded] = useState(false);
  const checkoutOpened = useRef(false);

  // Load Razorpay checkout.js once
  useEffect(() => {
    if (window.Razorpay) { setRzpLoaded(true); return; }
    const script = document.createElement('script');
    script.src = 'https://checkout.razorpay.com/v1/checkout.js';
    script.onload = () => setRzpLoaded(true);
    document.body.appendChild(script);
  }, []);

  const fetchAll = useCallback(async () => {
    try { const o = await orderApi.getById(Number(id)); setOrder(o.data.data); } catch {}
    try { const p = await paymentApi.getByOrder(Number(id)); setPayment(p.data.data); } catch {}
    try { const d = await deliveryApi.getByOrder(Number(id)); setDelivery(d.data.data); } catch {}
  }, [id]);

  useEffect(() => { fetchAll(); }, [fetchAll]);

  // Poll every 6s while not in terminal state
  useEffect(() => {
      if (!order || order.status === 'DELIVERED' || order.status === 'CANCELLED') return;
      if (payment?.status === 'PENDING_USER') return;  // ← don't poll while user is paying
      const t = setInterval(fetchAll, 6000);
      return () => clearInterval(t);
  }, [order, payment?.status, fetchAll]);

  // Open Razorpay Checkout when payment is awaiting user
  const openRazorpay = useCallback(() => {
    if (!payment?.gatewayOrderId || !rzpLoaded || !user) return;
    console.log("Razorpay Key:", import.meta.env.VITE_RAZORPAY_KEY_ID);
    console.log("Gateway Order:", payment?.gatewayOrderId);
    console.log("Amount:", payment?.amount);
    const options = {
      key: import.meta.env.VITE_RAZORPAY_KEY_ID,    // set in .env: VITE_RAZORPAY_KEY_ID=rzp_test_xxx
      amount: Math.round(payment.amount * 100),       // paise
      currency: 'INR',
      name: 'Food Delivery',
      description: `Order #${id}`,
      order_id: payment.gatewayOrderId,
      prefill: { name: user.name, email: user.email, contact: user.phone || '' },
      theme: { color: '#FF6B35' },
      handler: (_response: any) => {
          checkoutOpened.current = false;  // ← allow re-open on manual retry
          setTimeout(fetchAll, 2000);
      },
    };
    const rzp = new window.Razorpay(options);
    rzp.open();
  }, [payment, rzpLoaded, user, id, fetchAll]);

  // Auto-open checkout when gatewayOrderId is set and user hasn't paid yet
  useEffect(() => {
    if (payment?.status === 'PENDING_USER' && payment.gatewayOrderId && rzpLoaded && !checkoutOpened.current) {
        checkoutOpened.current = true;   // ← guard — only open once
        openRazorpay();
    }
}, [payment?.status, payment?.gatewayOrderId, rzpLoaded, openRazorpay]);

  if (!order) return <div style={s.loading}>Loading order...</div>;

  const isCancelled = order.status === 'CANCELLED';
  const stepIdx = STEPS.indexOf(order.status);

  return (
    <div style={s.page}>
      <div style={s.header}>
        <button style={s.back} onClick={() => navigate('/orders')}>← My Orders</button>
        <h1 style={s.title}>Order #{order.id}</h1>
        <span style={{ ...s.badge, background: STATUS_COLOR[order.status] || '#888' }}>
          {STATUS_LABEL[order.status] || order.status}
        </span>
      </div>

      <div style={s.body}>
        <div style={s.main}>
          {/* Progress */}
          {!isCancelled && (
            <div style={s.card}>
              <h3 style={s.cardTitle}>Order progress</h3>
              <div style={s.steps}>
                {STEPS.map((step, i) => (
                  <div key={step} style={s.stepWrap}>
                    <div style={{ ...s.dot, background: i <= stepIdx ? '#FF6B35' : '#e5e7eb' }} />
                    <span style={{ ...s.stepLabel, color: i <= stepIdx ? '#FF6B35' : '#9ca3af' }}>
                      {STATUS_LABEL[step]?.replace(/^[^\s]+\s/, '') || step}
                    </span>
                  </div>
                ))}
              </div>
            </div>
          )}

          {/* Razorpay payment prompt */}
          {payment?.status === 'PENDING_USER' && (
            <div style={{ ...s.card, border: '2px solid #FF6B35' }}>
              <h3 style={{ ...s.cardTitle, color: '#FF6B35' }}>💳 Complete your payment</h3>
              <p style={{ color: '#555', fontSize: 14, marginBottom: 16 }}>
                Your order is reserved. Complete payment to confirm it.
              </p>
              <button style={s.payBtn} onClick={openRazorpay}>
                Pay ₹{(Number(payment.amount)).toFixed(2)} with Razorpay
              </button>
            </div>
          )}

          {/* Order items */}
          <div style={s.card}>
            <h3 style={s.cardTitle}>Items</h3>
            {order.items.map((item, i) => (
              <div key={i} style={s.row}>
                <span>{item.foodName} × {item.quantity}</span>
                <span>₹{Number(item.subtotal).toFixed(2)}</span>
              </div>
            ))}
            <hr style={s.hr} />
            <div style={s.row}><span>Subtotal</span><span>₹{Number(order.totalAmount).toFixed(2)}</span></div>
            <div style={s.row}><span>Delivery fee</span><span>₹{Number(order.deliveryFee).toFixed(2)}</span></div>
            <div style={{ ...s.row, fontWeight: 700, fontSize: 16 }}>
              <span>Total</span>
              <span>₹{(Number(order.totalAmount) + Number(order.deliveryFee)).toFixed(2)}</span>
            </div>
          </div>

          {/* Payment info */}
          {payment && (
            <div style={s.card}>
              <h3 style={s.cardTitle}>Payment</h3>
              <div style={s.infoGrid}>
                <div style={s.infoRow}>
                  <span style={s.infoKey}>Status</span>
                  <span style={{ color: payment.status === 'COMPLETED' ? '#22c55e' : payment.status === 'FAILED' ? '#ef4444' : '#f59e0b' }}>
                    {payment.status}
                  </span>
                </div>
                <div style={s.infoRow}><span style={s.infoKey}>Amount</span><span>₹{Number(payment.amount).toFixed(2)}</span></div>
                <div style={s.infoRow}><span style={s.infoKey}>Method</span><span>{payment.method}</span></div>
                {payment.gatewayOrderId && (
                  <div style={s.infoRow}>
                    <span style={s.infoKey}>Razorpay Order</span>
                    <span style={{ fontFamily: 'monospace', fontSize: 12 }}>{payment.gatewayOrderId}</span>
                  </div>
                )}
                {payment.gatewayPaymentId && (
                  <div style={s.infoRow}>
                    <span style={s.infoKey}>Payment ID</span>
                    <span style={{ fontFamily: 'monospace', fontSize: 12 }}>{payment.gatewayPaymentId}</span>
                  </div>
                )}
                {payment.status === 'FAILED' && payment.failureReason && (
                  <div style={{ ...s.infoRow, color: '#ef4444' }}>
                    <span style={s.infoKey}>Reason</span><span>{payment.failureReason}</span>
                  </div>
                )}
              </div>
            </div>
          )}

          {/* Delivery info */}
          {delivery && (
            <div style={s.card}>
              <h3 style={s.cardTitle}>Delivery</h3>
              <div style={s.infoGrid}>
                <div style={s.infoRow}><span style={s.infoKey}>Status</span><span>{delivery.status}</span></div>
                {delivery.estimatedMinutes && (
                  <div style={s.infoRow}><span style={s.infoKey}>ETA</span><span>{delivery.estimatedMinutes} mins</span></div>
                )}
                {delivery.driverId && (
                  <div style={s.infoRow}><span style={s.infoKey}>Driver</span><span>Driver #{delivery.driverId}</span></div>
                )}
              </div>
            </div>
          )}
        </div>

        <div style={s.sidebar}>
          <div style={s.card}>
            <h3 style={s.cardTitle}>Order info</h3>
            <div style={s.infoGrid}>
              <div style={s.infoRow}><span style={s.infoKey}>Placed</span><span>{new Date(order.createdAt).toLocaleString()}</span></div>
              <div style={s.infoRow}><span style={s.infoKey}>Updated</span><span>{new Date(order.updatedAt).toLocaleString()}</span></div>
            </div>
          </div>
          <button style={s.refreshBtn} onClick={fetchAll}>🔄 Refresh</button>
        </div>
      </div>
    </div>
  );
}

const s: Record<string, React.CSSProperties> = {
  page:       { minHeight: '100vh', background: '#f8f8f8', fontFamily: 'sans-serif' },
  loading:    { display: 'flex', justifyContent: 'center', alignItems: 'center', height: '100vh' },
  header:     { background: '#fff', padding: '16px 28px', boxShadow: '0 2px 8px rgba(0,0,0,0.08)', display: 'flex', alignItems: 'center', gap: 16, flexWrap: 'wrap' },
  back:       { background: 'none', border: 'none', color: '#FF6B35', fontSize: 14, cursor: 'pointer' },
  title:      { fontWeight: 800, fontSize: 22, color: '#222', flex: 1 },
  badge:      { padding: '5px 14px', borderRadius: 20, color: '#fff', fontSize: 13, fontWeight: 700 },
  body:       { display: 'flex', gap: 20, padding: '20px 28px', maxWidth: 1000, margin: '0 auto', alignItems: 'flex-start' },
  main:       { flex: 1, minWidth: 0 },
  sidebar:    { width: 260, flexShrink: 0 },
  card:       { background: '#fff', borderRadius: 12, padding: 20, marginBottom: 16, boxShadow: '0 2px 8px rgba(0,0,0,0.06)' },
  cardTitle:  { fontWeight: 700, fontSize: 15, marginBottom: 14, color: '#222' },
  steps:      { display: 'flex', alignItems: 'flex-start', overflowX: 'auto' },
  stepWrap:   { display: 'flex', flexDirection: 'column', alignItems: 'center', flex: 1, minWidth: 60 },
  dot:        { width: 12, height: 12, borderRadius: '50%', marginBottom: 6, flexShrink: 0 },
  stepLabel:  { fontSize: 10, textAlign: 'center', lineHeight: 1.3 },
  row:        { display: 'flex', justifyContent: 'space-between', fontSize: 14, marginBottom: 8 },
  hr:         { border: 'none', borderTop: '1px solid #eee', margin: '10px 0' },
  infoGrid:   { display: 'flex', flexDirection: 'column', gap: 8 },
  infoRow:    { display: 'flex', justifyContent: 'space-between', fontSize: 13 },
  infoKey:    { color: '#888', fontWeight: 500 },
  payBtn:     { width: '100%', padding: 13, background: '#FF6B35', color: '#fff', border: 'none', borderRadius: 10, fontSize: 15, fontWeight: 700, cursor: 'pointer' },
  refreshBtn: { width: '100%', padding: 10, background: '#f3f4f6', border: '1px solid #e5e7eb', borderRadius: 8, cursor: 'pointer', fontWeight: 600, fontSize: 13 },
};
