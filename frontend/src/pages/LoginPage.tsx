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
      setError(err.response?.data?.error || 'Login failed');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div style={styles.container}>
      <div style={styles.card}>
        <h1 style={styles.title}>🍔 Food Delivery</h1>
        <h2 style={styles.subtitle}>Sign in</h2>
        {error && <div style={styles.error}>{error}</div>}
        <form onSubmit={handleSubmit}>
          <label style={styles.label}>Email</label>
          <input style={styles.input} type="email" value={email}
                 onChange={e => setEmail(e.target.value)} required />
          <label style={styles.label}>Password</label>
          <input style={styles.input} type="password" value={password}
                 onChange={e => setPassword(e.target.value)} required />
          <button style={styles.button} type="submit" disabled={loading}>
            {loading ? 'Signing in...' : 'Sign in'}
          </button>
        </form>
        <p style={styles.link}>
          Don't have an account? <Link to="/register">Register</Link>
        </p>
      </div>
    </div>
  );
}

const styles: Record<string, React.CSSProperties> = {
  container: { display:'flex', justifyContent:'center', alignItems:'center',
               minHeight:'100vh', background:'#f5f5f5' },
  card:      { background:'#fff', padding:'40px', borderRadius:'12px',
               boxShadow:'0 4px 20px rgba(0,0,0,0.1)', width:'400px' },
  title:     { textAlign:'center', fontSize:'28px', marginBottom:'4px' },
  subtitle:  { textAlign:'center', color:'#555', marginBottom:'24px' },
  label:     { display:'block', marginBottom:'6px', fontWeight:600, color:'#333' },
  input:     { width:'100%', padding:'10px 14px', border:'1px solid #ddd',
               borderRadius:'8px', fontSize:'15px', marginBottom:'16px',
               boxSizing:'border-box' },
  button:    { width:'100%', padding:'12px', background:'#FF6B35', color:'#fff',
               border:'none', borderRadius:'8px', fontSize:'16px', fontWeight:700,
               cursor:'pointer', marginTop:'8px' },
  error:     { background:'#fee', color:'#c33', padding:'10px 14px',
               borderRadius:'8px', marginBottom:'16px', fontSize:'14px' },
  link:      { textAlign:'center', marginTop:'16px', color:'#666' },
};
