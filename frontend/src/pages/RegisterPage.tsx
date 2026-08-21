import React, { useState } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import { useAuth } from '../hooks/useAuth';

export default function RegisterPage() {
  const { register } = useAuth();
  const navigate = useNavigate();
  const [form, setForm] = useState({
    name: '', email: '', password: '', phone: '',
    street: '', city: '', state: '', pincode: '',
  });
  const [error, setError]   = useState('');
  const [loading, setLoading] = useState(false);

  const set = (k: string) => (e: React.ChangeEvent<HTMLInputElement>) =>
    setForm(f => ({ ...f, [k]: e.target.value }));

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    setLoading(true);
    try {
      await register(
        form.name, form.email, form.password, form.phone,
        form.street ? { street: form.street, city: form.city, state: form.state, pincode: form.pincode, label: 'HOME' } : undefined
      );
      navigate('/');
    } catch (err: any) {
      setError(err.response?.data?.error || 'Registration failed');
    } finally {
      setLoading(false);
    }
  };

  const inp = (label: string, key: string, type = 'text', required = false) => (
    <div style={{ marginBottom: 14 }}>
      <label style={s.label}>{label}{required && <span style={{ color:'#e53' }}> *</span>}</label>
      <input style={s.input} type={type} value={(form as any)[key]}
             onChange={set(key)} required={required} />
    </div>
  );

  return (
    <div style={s.page}>
      <div style={s.card}>
        <h1 style={s.brand}>🍔 Food Delivery</h1>
        <h2 style={s.title}>Create account</h2>
        {error && <div style={s.err}>{error}</div>}
        <form onSubmit={handleSubmit}>
          <p style={s.section}>Account details</p>
          {inp('Full name', 'name', 'text', true)}
          {inp('Email', 'email', 'email', true)}
          {inp('Password (min 8 chars)', 'password', 'password', true)}
          {inp('Phone', 'phone')}
          <p style={s.section}>Delivery address <span style={{ fontWeight:400, color:'#888' }}>(optional)</span></p>
          {inp('Street', 'street')}
          <div style={{ display:'grid', gridTemplateColumns:'1fr 1fr', gap:10 }}>
            <div>
              <label style={s.label}>City</label>
              <input style={s.input} value={form.city} onChange={set('city')} />
            </div>
            <div>
              <label style={s.label}>Pincode</label>
              <input style={s.input} value={form.pincode} onChange={set('pincode')} />
            </div>
          </div>
          <button style={s.btn} type="submit" disabled={loading}>
            {loading ? 'Creating account...' : 'Create account'}
          </button>
        </form>
        <p style={s.link}>Already have an account? <Link to="/login">Sign in</Link></p>
      </div>
    </div>
  );
}

const s: Record<string, React.CSSProperties> = {
  page:    { display:'flex', justifyContent:'center', alignItems:'center', minHeight:'100vh', background:'#f5f5f5', padding:'20px' },
  card:    { background:'#fff', padding:'36px', borderRadius:'12px', boxShadow:'0 4px 20px rgba(0,0,0,0.1)', width:'100%', maxWidth:'440px' },
  brand:   { textAlign:'center', fontSize:'26px', margin:'0 0 4px' },
  title:   { textAlign:'center', color:'#555', marginBottom:'20px', fontWeight:600, fontSize:'18px' },
  section: { fontWeight:700, color:'#FF6B35', margin:'16px 0 10px', fontSize:'14px', textTransform:'uppercase', letterSpacing:'0.5px' },
  label:   { display:'block', marginBottom:'4px', fontWeight:600, color:'#333', fontSize:'13px' },
  input:   { width:'100%', padding:'9px 12px', border:'1px solid #ddd', borderRadius:'8px', fontSize:'14px', boxSizing:'border-box' },
  btn:     { width:'100%', padding:'12px', background:'#FF6B35', color:'#fff', border:'none', borderRadius:'8px', fontSize:'15px', fontWeight:700, cursor:'pointer', marginTop:'16px' },
  err:     { background:'#fee', color:'#c33', padding:'10px 14px', borderRadius:'8px', marginBottom:'16px', fontSize:'14px' },
  link:    { textAlign:'center', marginTop:'16px', color:'#666', fontSize:'14px' },
};
