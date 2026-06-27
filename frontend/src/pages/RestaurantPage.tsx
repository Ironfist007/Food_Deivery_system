import React, { useEffect, useState } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { restaurantApi, orderApi } from '../services/api';
import { useAuth } from '../hooks/useAuth';

interface MenuItem { id: number; name: string; description: string; price: number; veg: boolean; available: boolean; }
interface Restaurant { id: number; name: string; description: string; cuisineType: string; city: string; rating: number; }
interface CartItem extends MenuItem { quantity: number; }

export default function RestaurantPage() {
  const { id }      = useParams<{ id: string }>();
  const { user }    = useAuth();
  const navigate    = useNavigate();
  const [restaurant, setRestaurant] = useState<Restaurant | null>(null);
  const [menu, setMenu]             = useState<MenuItem[]>([]);
  const [cart, setCart]             = useState<Map<number, CartItem>>(new Map());
  const [placing, setPlacing]       = useState(false);
  const [error, setError]           = useState('');

  useEffect(() => {
    const rid = Number(id);
    restaurantApi.getById(rid).then(r => setRestaurant(r.data.data));
    restaurantApi.getMenu(rid).then(r => setMenu(r.data.data));
  }, [id]);

  const addToCart = (item: MenuItem) => {
    setCart(prev => {
      const next = new Map(prev);
      const existing = next.get(item.id);
      next.set(item.id, { ...item, quantity: (existing?.quantity || 0) + 1 });
      return next;
    });
  };

  const removeFromCart = (itemId: number) => {
    setCart(prev => {
      const next = new Map(prev);
      const existing = next.get(itemId);
      if (existing && existing.quantity > 1) {
        next.set(itemId, { ...existing, quantity: existing.quantity - 1 });
      } else {
        next.delete(itemId);
      }
      return next;
    });
  };

  const cartItems   = Array.from(cart.values());
  const cartTotal   = cartItems.reduce((sum, i) => sum + i.price * i.quantity, 0);
  const deliveryFee = 30;

  const placeOrder = async () => {
    if (!user || cartItems.length === 0) return;
    setPlacing(true);
    setError('');
    try {
      const res = await orderApi.create({
        restaurantId: Number(id),
        deliveryAddressId: 1,   // real: let user pick address
        items: cartItems.map(i => ({ menuItemId: i.id, quantity: i.quantity })),
      });
      navigate(`/orders/${res.data.data.id}`);
    } catch (err: any) {
      setError(err.response?.data?.error || 'Failed to place order');
    } finally {
      setPlacing(false);
    }
  };

  if (!restaurant) return <div style={styles.loading}>Loading...</div>;

  return (
    <div style={styles.page}>
      {/* Header */}
      <div style={styles.header}>
        <button style={styles.back} onClick={() => navigate('/')}>← Back</button>
        <h1 style={styles.name}>{restaurant.name}</h1>
        <p style={styles.meta}>{restaurant.cuisineType} · ⭐ {Number(restaurant.rating).toFixed(1)} · 📍 {restaurant.city}</p>
      </div>

      <div style={styles.body}>
        {/* Menu */}
        <div style={styles.menu}>
          <h2 style={styles.menuTitle}>Menu</h2>
          {menu.map(item => (
            <div key={item.id} style={styles.item}>
              <div>
                <span style={item.veg ? styles.vegDot : styles.nonVegDot} />
                <span style={styles.itemName}>{item.name}</span>
                <p style={styles.itemDesc}>{item.description}</p>
                <p style={styles.itemPrice}>₹{Number(item.price).toFixed(2)}</p>
              </div>
              <div style={styles.qty}>
                {cart.get(item.id) ? (
                  <>
                    <button style={styles.qtyBtn} onClick={() => removeFromCart(item.id)}>−</button>
                    <span style={styles.qtyNum}>{cart.get(item.id)!.quantity}</span>
                    <button style={styles.qtyBtn} onClick={() => addToCart(item)}>+</button>
                  </>
                ) : (
                  <button style={styles.addBtn} onClick={() => addToCart(item)}
                          disabled={!item.available}>
                    {item.available ? 'ADD' : 'Unavailable'}
                  </button>
                )}
              </div>
            </div>
          ))}
        </div>

        {/* Cart */}
        <div style={styles.cart}>
          <h2 style={styles.cartTitle}>Your Cart</h2>
          {cartItems.length === 0
            ? <p style={styles.emptyCart}>Add items to get started</p>
            : (
              <>
                {cartItems.map(i => (
                  <div key={i.id} style={styles.cartRow}>
                    <span>{i.name} × {i.quantity}</span>
                    <span>₹{(i.price * i.quantity).toFixed(2)}</span>
                  </div>
                ))}
                <hr style={styles.hr} />
                <div style={styles.cartRow}><span>Subtotal</span><span>₹{cartTotal.toFixed(2)}</span></div>
                <div style={styles.cartRow}><span>Delivery fee</span><span>₹{deliveryFee}</span></div>
                <div style={{ ...styles.cartRow, fontWeight:700, fontSize:'17px' }}>
                  <span>Total</span><span>₹{(cartTotal + deliveryFee).toFixed(2)}</span>
                </div>
                {error && <p style={styles.error}>{error}</p>}
                <button style={styles.orderBtn} onClick={placeOrder} disabled={placing}>
                  {placing ? 'Placing order...' : 'Place Order'}
                </button>
              </>
            )}
        </div>
      </div>
    </div>
  );
}

const styles: Record<string, React.CSSProperties> = {
  page:       { minHeight:'100vh', background:'#f8f8f8', fontFamily:'sans-serif' },
  loading:    { display:'flex', justifyContent:'center', alignItems:'center', height:'100vh', fontSize:'18px' },
  header:     { background:'#fff', padding:'24px 32px', boxShadow:'0 2px 8px rgba(0,0,0,0.08)' },
  back:       { background:'none', border:'none', color:'#FF6B35', fontSize:'16px', cursor:'pointer', marginBottom:'8px' },
  name:       { fontSize:'28px', fontWeight:800, color:'#222', margin:'0 0 4px' },
  meta:       { color:'#666', fontSize:'14px', margin:0 },
  body:       { display:'flex', gap:'24px', padding:'24px 32px', maxWidth:'1100px', margin:'0 auto' },
  menu:       { flex:1 },
  menuTitle:  { fontSize:'20px', fontWeight:700, marginBottom:'16px' },
  item:       { background:'#fff', borderRadius:'10px', padding:'16px', marginBottom:'12px',
                display:'flex', justifyContent:'space-between', alignItems:'center',
                boxShadow:'0 1px 6px rgba(0,0,0,0.06)' },
  vegDot:     { display:'inline-block', width:10, height:10, borderRadius:'50%',
                background:'#22c55e', marginRight:8 },
  nonVegDot:  { display:'inline-block', width:10, height:10, borderRadius:'50%',
                background:'#ef4444', marginRight:8 },
  itemName:   { fontWeight:600, color:'#222', fontSize:'15px' },
  itemDesc:   { color:'#777', fontSize:'13px', margin:'4px 0' },
  itemPrice:  { fontWeight:700, color:'#333', fontSize:'15px' },
  qty:        { display:'flex', alignItems:'center', gap:'8px' },
  qtyBtn:     { width:30, height:30, borderRadius:'50%', border:'2px solid #FF6B35',
                background:'#fff', color:'#FF6B35', fontSize:'18px', cursor:'pointer',
                display:'flex', alignItems:'center', justifyContent:'center' },
  qtyNum:     { fontWeight:700, fontSize:'16px', minWidth:20, textAlign:'center' },
  addBtn:     { padding:'6px 18px', background:'#FF6B35', color:'#fff', border:'none',
                borderRadius:'8px', fontWeight:700, cursor:'pointer' },
  cart:       { width:320, background:'#fff', borderRadius:'12px', padding:'24px',
                boxShadow:'0 2px 12px rgba(0,0,0,0.08)', height:'fit-content', position:'sticky', top:24 },
  cartTitle:  { fontSize:'18px', fontWeight:700, marginBottom:'16px' },
  emptyCart:  { color:'#aaa', textAlign:'center', padding:'24px 0', fontSize:'14px' },
  cartRow:    { display:'flex', justifyContent:'space-between', marginBottom:'10px', fontSize:'14px' },
  hr:         { border:'none', borderTop:'1px solid #eee', margin:'12px 0' },
  orderBtn:   { width:'100%', padding:'13px', background:'#FF6B35', color:'#fff', border:'none',
                borderRadius:'10px', fontSize:'16px', fontWeight:700, cursor:'pointer', marginTop:'16px' },
  error:      { color:'#c33', fontSize:'13px', marginTop:'8px' },
};
