import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { orderApi } from '../services/api';
import { useAuth } from '../hooks/useAuth';

interface Order {
  id: number;
  status: string;
  totalAmount: number;
  deliveryFee: number;
  createdAt: string;
  items: { foodName: string; quantity: number; subtotal: number }[];
}

const STATUS_COLORS: Record<string, string> = {
  PENDING:             '#f59e0b',
  INVENTORY_CHECKING:  '#3b82f6',
  PAYMENT_PENDING:     '#8b5cf6',
  CONFIRMED:           '#10b981',
  PREPARING:           '#f97316',
  DRIVER_ASSIGNED:     '#06b6d4',
  OUT_FOR_DELIVERY:    '#6366f1',
  DELIVERED:           '#22c55e',
  CANCELLED:           '#ef4444',
};

const STATUS_LABEL: Record<string, string> = {
  PENDING:             '⏳ Pending',
  INVENTORY_CHECKING:  '🔍 Checking stock',
  PAYMENT_PENDING:     '💳 Processing payment',
  CONFIRMED:           '✅ Confirmed',
  PREPARING:           '👨‍🍳 Preparing',
  DRIVER_ASSIGNED:     '🛵 Driver assigned',
  OUT_FOR_DELIVERY:    '🚀 Out for delivery',
  DELIVERED:           '🎉 Delivered',
  CANCELLED:           '❌ Cancelled',
};

export default function OrdersPage() {
  const { user }            = useAuth();
  const navigate            = useNavigate();
  const [orders, setOrders] = useState<Order[]>([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (!user) return;
    orderApi.getMyOrders(user.id)
      .then(r => setOrders(r.data.data))
      .catch(console.error)
      .finally(() => setLoading(false));
  }, [user]);

  // Poll every 10 seconds for status updates
  useEffect(() => {
    const interval = setInterval(() => {
      if (!user) return;
      orderApi.getMyOrders(user.id).then(r => setOrders(r.data.data)).catch(() => {});
    }, 10000);
    return () => clearInterval(interval);
  }, [user]);

  return (
    <div style={styles.page}>
      <nav style={styles.nav}>
        <button style={styles.back} onClick={() => navigate('/')}>← Home</button>
        <h1 style={styles.title}>My Orders</h1>
        <div />
      </nav>

      <div style={styles.list}>
        {loading && <p style={styles.msg}>Loading orders...</p>}
        {!loading && orders.length === 0 && (
          <div style={styles.empty}>
            <p style={{ fontSize:48 }}>🍽️</p>
            <p>No orders yet. Go find something delicious!</p>
            <button style={styles.browseBtn} onClick={() => navigate('/')}>Browse Restaurants</button>
          </div>
        )}
        {orders.map(order => (
          <div key={order.id} style={styles.card} onClick={() => navigate(`/orders/${order.id}`)}>
            <div style={styles.cardTop}>
              <span style={styles.orderId}>Order #{order.id}</span>
              <span style={{ ...styles.badge, background: STATUS_COLORS[order.status] || '#888' }}>
                {STATUS_LABEL[order.status] || order.status}
              </span>
            </div>
            <div style={styles.items}>
              {order.items?.slice(0, 3).map((item, i) => (
                <span key={i} style={styles.itemChip}>{item.foodName} ×{item.quantity}</span>
              ))}
              {order.items?.length > 3 && <span style={styles.more}>+{order.items.length - 3} more</span>}
            </div>
            <div style={styles.cardBottom}>
              <span style={styles.amount}>₹{(Number(order.totalAmount) + Number(order.deliveryFee)).toFixed(2)}</span>
              <span style={styles.date}>{new Date(order.createdAt).toLocaleDateString('en-IN', {
                day:'numeric', month:'short', hour:'2-digit', minute:'2-digit'
              })}</span>
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}

const styles: Record<string, React.CSSProperties> = {
  page:      { minHeight:'100vh', background:'#f8f8f8', fontFamily:'sans-serif' },
  nav:       { display:'flex', alignItems:'center', justifyContent:'space-between',
               background:'#fff', padding:'16px 32px', boxShadow:'0 2px 8px rgba(0,0,0,0.08)' },
  back:      { background:'none', border:'none', color:'#FF6B35', fontSize:'16px', cursor:'pointer' },
  title:     { fontSize:'22px', fontWeight:800, color:'#222' },
  list:      { maxWidth:'700px', margin:'32px auto', padding:'0 16px' },
  card:      { background:'#fff', borderRadius:'12px', padding:'20px', marginBottom:'16px',
               boxShadow:'0 2px 10px rgba(0,0,0,0.08)', cursor:'pointer' },
  cardTop:   { display:'flex', justifyContent:'space-between', alignItems:'center', marginBottom:'12px' },
  orderId:   { fontWeight:700, fontSize:'16px', color:'#222' },
  badge:     { padding:'4px 12px', borderRadius:'20px', color:'#fff', fontSize:'13px', fontWeight:600 },
  items:     { display:'flex', flexWrap:'wrap', gap:'6px', marginBottom:'12px' },
  itemChip:  { background:'#f3f4f6', padding:'3px 10px', borderRadius:'20px', fontSize:'13px', color:'#555' },
  more:      { color:'#888', fontSize:'13px', padding:'3px 0' },
  cardBottom:{ display:'flex', justifyContent:'space-between', alignItems:'center' },
  amount:    { fontWeight:700, fontSize:'17px', color:'#FF6B35' },
  date:      { color:'#888', fontSize:'13px' },
  msg:       { textAlign:'center', color:'#888', padding:'40px', fontSize:'16px' },
  empty:     { textAlign:'center', padding:'60px 20px', color:'#666' },
  browseBtn: { marginTop:'16px', padding:'12px 28px', background:'#FF6B35', color:'#fff',
               border:'none', borderRadius:'10px', fontSize:'15px', fontWeight:700, cursor:'pointer' },
};
