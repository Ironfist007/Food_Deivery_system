import React, { useState } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import { useAuth } from '../hooks/useAuth';

export default function LoginPage() {
  const { login } = useAuth();
  const navigate  = useNavigate();
  const [email, setEmail]       = useState('');
  const [password, setPassword] = useState('');
  const [error, setError]       = useState('');
  const [loading, setLoading]   = useState(false);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    setLoading(true);
    try {
      await login(email, password);
      navigate('/');
    } catch (err: any) {
      setError(err.response?.data?.error || 'Invalid email or password');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div style={s.page}>
      <div style={s.card}>
        <h1 style={s.brand}>🍔 Food Delivery</h1>
        <h2 style={s.subtitle}>Sign in to your account</h2>
        {error && <div style={s.error}>{error}</div>}
        <form onSubmit={handleSubmit}>
          <label style={s.label}>Email</label>
          <input style={s.input} type="email" value={email}
                 onChange={e => setEmail(e.target.value)} required autoFocus />
          <label style={s.label}>Password</label>
          <input style={s.input} type="password" value={password}
                 onChange={e => setPassword(e.target.value)} required />
          <button style={s.btn} type="submit" disabled={loading}>
            {loading ? 'Signing in...' : 'Sign in'}
          </button>
        </form>
        <p style={s.link}>
          Don't have an account? <Link to="/register" style={{ color:'#FF6B35', fontWeight:600 }}>Register</Link>
        </p>
      </div>
    </div>
  );
}

const s: Record<string, React.CSSProperties> = {
  page:     { display:'flex', justifyContent:'center', alignItems:'center',
              minHeight:'100vh', background:'#f5f5f5' },
  card:     { background:'#fff', padding:'40px', borderRadius:'12px',
              boxShadow:'0 4px 20px rgba(0,0,0,0.1)', width:'100%', maxWidth:'400px' },
  brand:    { textAlign:'center', fontSize:'28px', marginBottom:'4px' },
  subtitle: { textAlign:'center', color:'#555', marginBottom:'24px', fontWeight:600, fontSize:'16px' },
  label:    { display:'block', marginBottom:'5px', fontWeight:600, color:'#333', fontSize:'13px' },
  input:    { width:'100%', padding:'10px 14px', border:'1px solid #ddd', borderRadius:'8px',
              fontSize:'14px', marginBottom:'14px', boxSizing:'border-box' },
  btn:      { width:'100%', padding:'12px', background:'#FF6B35', color:'#fff',
              border:'none', borderRadius:'8px', fontSize:'15px', fontWeight:700,
              cursor:'pointer', marginTop:'6px' },
  error:    { background:'#fee', color:'#c33', padding:'10px 14px',
              borderRadius:'8px', marginBottom:'16px', fontSize:'13px' },
  link:     { textAlign:'center', marginTop:'16px', color:'#666', fontSize:'14px' },
};
