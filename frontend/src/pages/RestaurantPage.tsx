import React, { useEffect, useState } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { restaurantApi, orderApi, authApi } from '../services/api';
import { useAuth } from '../hooks/useAuth';

interface MenuItem { id: number; name: string; description: string; price: number; veg: boolean; available: boolean; }
interface Restaurant { id: number; name: string; description: string; cuisineType: string; city: string; rating: number; }
interface CartItem extends MenuItem { quantity: number; }
interface Address { id: number; label: string; street: string; city: string; pincode: string; }

export default function RestaurantPage() {
  const { id }   = useParams<{ id: string }>();
  const { user } = useAuth();
  const navigate = useNavigate();

  const [restaurant, setRestaurant]   = useState<Restaurant | null>(null);
  const [menu, setMenu]               = useState<MenuItem[]>([]);
  const [cart, setCart]               = useState<Map<number, CartItem>>(new Map());
  const [addresses, setAddresses]     = useState<Address[]>([]);
  const [selectedAddr, setSelectedAddr] = useState<number | null>(null);
  const [placing, setPlacing]         = useState(false);
  const [error, setError]             = useState('');
  const [showAddrForm, setShowAddrForm] = useState(false);
  const [newAddr, setNewAddr]         = useState({ street: '', city: '', pincode: '' });

  useEffect(() => {
    const rid = Number(id);
    restaurantApi.getById(rid).then(r => setRestaurant(r.data.data)).catch(console.error);
    restaurantApi.getMenu(rid).then(r => setMenu(r.data.data)).catch(console.error);
  }, [id]);

  useEffect(() => {
    if (!user) return;
    authApi.getAddresses(user.id).then(r => {
      const addrs = r.data.data;
      setAddresses(addrs);
      if (addrs.length > 0) setSelectedAddr(addrs[0].id);
    }).catch(console.error);
  }, [user]);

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
      if (existing && existing.quantity > 1) next.set(itemId, { ...existing, quantity: existing.quantity - 1 });
      else next.delete(itemId);
      return next;
    });
  };

  const saveAddress = async () => {
    if (!user || !newAddr.street || !newAddr.city || !newAddr.pincode) return;
    try {
      const res = await authApi.addAddress(user.id, { ...newAddr, label: 'HOME' });
      const saved = res.data.data;
      setAddresses(prev => [...prev, saved]);
      setSelectedAddr(saved.id);
      setShowAddrForm(false);
      setNewAddr({ street: '', city: '', pincode: '' });
    } catch (e) { setError('Failed to save address'); }
  };

  const cartItems   = Array.from(cart.values());
  const cartTotal   = cartItems.reduce((s, i) => s + i.price * i.quantity, 0);
  const deliveryFee = 30;

  const placeOrder = async () => {
    if (!user || cartItems.length === 0) return;
    if (!selectedAddr) { setError('Please select a delivery address'); return; }
    setPlacing(true); setError('');
    try {
      const res = await orderApi.create({
        restaurantId: Number(id),
        deliveryAddressId: selectedAddr,
        items: cartItems.map(i => ({ menuItemId: i.id, quantity: i.quantity })),
      });
      navigate(`/orders/${res.data.data.id}`);
    } catch (err: any) {
      setError(err.response?.data?.error || 'Failed to place order');
    } finally { setPlacing(false); }
  };

  if (!restaurant) return <div style={s.loading}>Loading...</div>;

  return (
    <div style={s.page}>
      <div style={s.header}>
        <button style={s.back} onClick={() => navigate('/')}>← Back</button>
        <h1 style={s.name}>{restaurant.name}</h1>
        <p style={s.meta}>{restaurant.cuisineType} · ⭐ {Number(restaurant.rating).toFixed(1)} · 📍 {restaurant.city}</p>
      </div>

      <div style={s.body}>
        {/* Menu */}
        <div style={s.menu}>
          <h2 style={s.sectionTitle}>Menu</h2>
          {menu.map(item => (
            <div key={item.id} style={s.item}>
              <div style={{ flex: 1 }}>
                <div style={{ display:'flex', alignItems:'center', gap:6 }}>
                  <span style={item.veg ? s.vegDot : s.nonVegDot} />
                  <span style={s.itemName}>{item.name}</span>
                </div>
                {item.description && <p style={s.itemDesc}>{item.description}</p>}
                <p style={s.itemPrice}>₹{Number(item.price).toFixed(2)}</p>
              </div>
              <div style={s.qty}>
                {cart.get(item.id) ? (
                  <>
                    <button style={s.qBtn} onClick={() => removeFromCart(item.id)}>−</button>
                    <span style={s.qNum}>{cart.get(item.id)!.quantity}</span>
                    <button style={s.qBtn} onClick={() => addToCart(item)}>+</button>
                  </>
                ) : (
                  <button style={item.available ? s.addBtn : s.disabledBtn}
                          onClick={() => addToCart(item)} disabled={!item.available}>
                    {item.available ? 'ADD' : 'N/A'}
                  </button>
                )}
              </div>
            </div>
          ))}
        </div>

        {/* Cart */}
        <div style={s.cart}>
          <h2 style={s.sectionTitle}>Your Cart</h2>
          {cartItems.length === 0
            ? <p style={s.empty}>Add items to get started</p>
            : <>
                {cartItems.map(i => (
                  <div key={i.id} style={s.cartRow}>
                    <span>{i.name} × {i.quantity}</span>
                    <span>₹{(i.price * i.quantity).toFixed(2)}</span>
                  </div>
                ))}
                <hr style={s.hr} />
                <div style={s.cartRow}><span>Subtotal</span><span>₹{cartTotal.toFixed(2)}</span></div>
                <div style={s.cartRow}><span>Delivery</span><span>₹{deliveryFee}</span></div>
                <div style={{ ...s.cartRow, fontWeight:700, fontSize:16 }}>
                  <span>Total</span><span>₹{(cartTotal + deliveryFee).toFixed(2)}</span>
                </div>

                {/* Address picker */}
                <div style={{ marginTop:16 }}>
                  <p style={s.addrLabel}>📍 Deliver to</p>
                  {addresses.map(a => (
                    <label key={a.id} style={s.addrOption}>
                      <input type="radio" name="addr" value={a.id}
                             checked={selectedAddr === a.id}
                             onChange={() => setSelectedAddr(a.id)} />
                      <span style={{ marginLeft:8 }}>{a.label} — {a.street}, {a.city} {a.pincode}</span>
                    </label>
                  ))}
                  {!showAddrForm
                    ? <button style={s.addAddrBtn} onClick={() => setShowAddrForm(true)}>+ Add address</button>
                    : <div style={s.addrForm}>
                        <input style={s.addrInput} placeholder="Street *" value={newAddr.street}
                               onChange={e => setNewAddr(p => ({...p, street: e.target.value}))} />
                        <div style={{ display:'grid', gridTemplateColumns:'1fr 1fr', gap:6 }}>
                          <input style={s.addrInput} placeholder="City *" value={newAddr.city}
                                 onChange={e => setNewAddr(p => ({...p, city: e.target.value}))} />
                          <input style={s.addrInput} placeholder="Pincode *" value={newAddr.pincode}
                                 onChange={e => setNewAddr(p => ({...p, pincode: e.target.value}))} />
                        </div>
                        <div style={{ display:'flex', gap:8, marginTop:4 }}>
                          <button style={s.saveBtn} onClick={saveAddress}>Save</button>
                          <button style={s.cancelBtn} onClick={() => setShowAddrForm(false)}>Cancel</button>
                        </div>
                      </div>
                  }
                  {addresses.length === 0 && !showAddrForm &&
                    <p style={{ color:'#e53', fontSize:12, marginTop:4 }}>Please add a delivery address</p>}
                </div>

                {error && <p style={s.errorMsg}>{error}</p>}
                <button style={s.orderBtn} onClick={placeOrder}
                        disabled={placing || !selectedAddr || cartItems.length === 0}>
                  {placing ? 'Placing order...' : 'Place Order'}
                </button>
              </>
          }
        </div>
      </div>
    </div>
  );
}

const s: Record<string, React.CSSProperties> = {
  page:        { minHeight:'100vh', background:'#f8f8f8', fontFamily:'sans-serif' },
  loading:     { display:'flex', justifyContent:'center', alignItems:'center', height:'100vh' },
  header:      { background:'#fff', padding:'20px 28px', boxShadow:'0 2px 8px rgba(0,0,0,0.08)' },
  back:        { background:'none', border:'none', color:'#FF6B35', fontSize:'15px', cursor:'pointer', marginBottom:6 },
  name:        { fontSize:'26px', fontWeight:800, color:'#222', margin:'0 0 4px' },
  meta:        { color:'#666', fontSize:'13px', margin:0 },
  body:        { display:'flex', gap:20, padding:'20px 28px', maxWidth:1100, margin:'0 auto', alignItems:'flex-start' },
  menu:        { flex:1, minWidth:0 },
  sectionTitle:{ fontSize:'18px', fontWeight:700, marginBottom:12 },
  item:        { background:'#fff', borderRadius:10, padding:'14px 16px', marginBottom:10,
                 display:'flex', justifyContent:'space-between', alignItems:'center',
                 boxShadow:'0 1px 6px rgba(0,0,0,0.06)' },
  vegDot:      { display:'inline-block', width:10, height:10, borderRadius:'50%', background:'#22c55e' },
  nonVegDot:   { display:'inline-block', width:10, height:10, borderRadius:'50%', background:'#ef4444' },
  itemName:    { fontWeight:600, color:'#222', fontSize:'15px' },
  itemDesc:    { color:'#777', fontSize:'12px', margin:'3px 0' },
  itemPrice:   { fontWeight:700, color:'#333', fontSize:'14px', marginTop:4 },
  qty:         { display:'flex', alignItems:'center', gap:8 },
  qBtn:        { width:28, height:28, borderRadius:'50%', border:'2px solid #FF6B35',
                 background:'#fff', color:'#FF6B35', fontSize:'16px', cursor:'pointer',
                 display:'flex', alignItems:'center', justifyContent:'center', flexShrink:0 },
  qNum:        { fontWeight:700, fontSize:'15px', minWidth:20, textAlign:'center' },
  addBtn:      { padding:'5px 14px', background:'#FF6B35', color:'#fff', border:'none',
                 borderRadius:8, fontWeight:700, cursor:'pointer', fontSize:'13px' },
  disabledBtn: { padding:'5px 14px', background:'#ccc', color:'#888', border:'none',
                 borderRadius:8, fontSize:'13px' },
  cart:        { width:300, background:'#fff', borderRadius:12, padding:20,
                 boxShadow:'0 2px 12px rgba(0,0,0,0.08)', position:'sticky', top:20 },
  empty:       { color:'#aaa', textAlign:'center', padding:'20px 0', fontSize:'13px' },
  cartRow:     { display:'flex', justifyContent:'space-between', marginBottom:8, fontSize:'13px' },
  hr:          { border:'none', borderTop:'1px solid #eee', margin:'10px 0' },
  addrLabel:   { fontWeight:700, fontSize:'13px', marginBottom:6 },
  addrOption:  { display:'flex', alignItems:'flex-start', fontSize:'12px', marginBottom:6,
                 cursor:'pointer', lineHeight:1.4 },
  addAddrBtn:  { background:'none', border:'1px dashed #FF6B35', color:'#FF6B35',
                 padding:'5px 10px', borderRadius:6, cursor:'pointer', fontSize:'12px', marginTop:4 },
  addrForm:    { display:'flex', flexDirection:'column', gap:6, marginTop:8 },
  addrInput:   { padding:'7px 10px', border:'1px solid #ddd', borderRadius:6, fontSize:'12px' },
  saveBtn:     { padding:'6px 14px', background:'#FF6B35', color:'#fff', border:'none',
                 borderRadius:6, cursor:'pointer', fontSize:'12px', fontWeight:700 },
  cancelBtn:   { padding:'6px 14px', background:'#f3f4f6', color:'#666', border:'none',
                 borderRadius:6, cursor:'pointer', fontSize:'12px' },
  orderBtn:    { width:'100%', padding:12, background:'#FF6B35', color:'#fff', border:'none',
                 borderRadius:10, fontSize:'15px', fontWeight:700, cursor:'pointer', marginTop:14 },
  errorMsg:    { color:'#c33', fontSize:'12px', marginTop:6 },
};
