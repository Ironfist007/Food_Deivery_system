import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { restaurantApi } from '../services/api';
import { useAuth } from '../hooks/useAuth';

interface Restaurant {
  id: number;
  name: string;
  description: string;
  cuisineType: string;
  city: string;
  rating: number;
  active: boolean;
}

export default function HomePage() {
  const { user, logout }            = useAuth();
  const navigate                    = useNavigate();
  const [restaurants, setRestaurants] = useState<Restaurant[]>([]);
  const [loading, setLoading]       = useState(true);
  const [search, setSearch]         = useState('');

  useEffect(() => {
    restaurantApi.getAll()
      .then(r => setRestaurants(r.data.data))
      .catch(console.error)
      .finally(() => setLoading(false));
  }, []);

  const filtered = restaurants.filter(r =>
    r.name.toLowerCase().includes(search.toLowerCase()) ||
    r.cuisineType?.toLowerCase().includes(search.toLowerCase())
  );

  return (
    <div style={styles.page}>
      {/* Nav */}
      <nav style={styles.nav}>
        <span style={styles.brand}>🍔 FoodDelivery</span>
        <div style={styles.navRight}>
          <span style={styles.welcome}>Hi, {user?.name}</span>
          <button style={styles.navBtn} onClick={() => navigate('/orders')}>My Orders</button>
          <button style={styles.navBtnGhost} onClick={logout}>Logout</button>
        </div>
      </nav>

      {/* Hero */}
      <div style={styles.hero}>
        <h1 style={styles.heroTitle}>What are you craving?</h1>
        <input style={styles.search} placeholder="Search restaurants or cuisines..."
               value={search} onChange={e => setSearch(e.target.value)} />
      </div>

      {/* Restaurant Grid */}
      <div style={styles.grid}>
        {loading && <p style={styles.msg}>Loading restaurants...</p>}
        {!loading && filtered.length === 0 && <p style={styles.msg}>No restaurants found.</p>}
        {filtered.map(r => (
          <div key={r.id} style={styles.card} onClick={() => navigate(`/restaurant/${r.id}`)}>
            <div style={styles.cardImg}>🍽️</div>
            <div style={styles.cardBody}>
              <h3 style={styles.cardTitle}>{r.name}</h3>
              <p style={styles.cardCuisine}>{r.cuisineType}</p>
              <p style={styles.cardDesc}>{r.description}</p>
              <div style={styles.cardFooter}>
                <span style={styles.rating}>⭐ {Number(r.rating).toFixed(1)}</span>
                <span style={styles.city}>📍 {r.city}</span>
              </div>
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}

const styles: Record<string, React.CSSProperties> = {
  page:        { minHeight:'100vh', background:'#f8f8f8', fontFamily:'sans-serif' },
  nav:         { display:'flex', justifyContent:'space-between', alignItems:'center',
                 background:'#fff', padding:'14px 32px',
                 boxShadow:'0 2px 8px rgba(0,0,0,0.08)' },
  brand:       { fontSize:'22px', fontWeight:800, color:'#FF6B35' },
  navRight:    { display:'flex', alignItems:'center', gap:'16px' },
  welcome:     { color:'#555', fontSize:'14px' },
  navBtn:      { padding:'8px 18px', background:'#FF6B35', color:'#fff',
                 border:'none', borderRadius:'8px', cursor:'pointer', fontWeight:600 },
  navBtnGhost: { padding:'8px 18px', background:'transparent', color:'#FF6B35',
                 border:'2px solid #FF6B35', borderRadius:'8px', cursor:'pointer', fontWeight:600 },
  hero:        { background:'linear-gradient(135deg,#FF6B35,#f7931e)', padding:'60px 32px',
                 textAlign:'center' },
  heroTitle:   { color:'#fff', fontSize:'36px', fontWeight:800, marginBottom:'20px' },
  search:      { width:'100%', maxWidth:'560px', padding:'14px 20px', fontSize:'16px',
                 borderRadius:'50px', border:'none', outline:'none',
                 boxShadow:'0 4px 16px rgba(0,0,0,0.15)' },
  grid:        { display:'grid', gridTemplateColumns:'repeat(auto-fill,minmax(300px,1fr))',
                 gap:'24px', padding:'32px', maxWidth:'1200px', margin:'0 auto' },
  card:        { background:'#fff', borderRadius:'12px', overflow:'hidden',
                 boxShadow:'0 2px 12px rgba(0,0,0,0.08)', cursor:'pointer',
                 transition:'transform 0.2s', },
  cardImg:     { height:'140px', background:'#ffe8dc', display:'flex',
                 alignItems:'center', justifyContent:'center', fontSize:'48px' },
  cardBody:    { padding:'16px' },
  cardTitle:   { fontSize:'18px', fontWeight:700, marginBottom:'4px', color:'#222' },
  cardCuisine: { color:'#FF6B35', fontSize:'13px', fontWeight:600, marginBottom:'6px' },
  cardDesc:    { color:'#666', fontSize:'13px', marginBottom:'12px',
                 overflow:'hidden', display:'-webkit-box',
                 WebkitLineClamp:2, WebkitBoxOrient:'vertical' },
  cardFooter:  { display:'flex', justifyContent:'space-between', alignItems:'center' },
  rating:      { fontSize:'14px', color:'#333', fontWeight:600 },
  city:        { fontSize:'13px', color:'#888' },
  msg:         { gridColumn:'1/-1', textAlign:'center', color:'#888', fontSize:'16px', padding:'40px' },
};
