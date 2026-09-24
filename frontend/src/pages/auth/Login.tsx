import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Eye, EyeOff } from 'lucide-react';

const API_URL = 'http://localhost:8000/api';

const Login = () => {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const navigate = useNavigate();

  const handleLogin = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!email || !password) {
      setError('Please enter both email and password');
      return;
    }
    setLoading(true);
    setError('');
    
    try {
      const response = await fetch(`${API_URL}/auth/login`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ email, password })
      });
      const data = await response.json();

      if (!response.ok) {
        setError(data.detail || 'Unable to sign in. Please verify your email or try again.');
      } else if (data.token) {
        localStorage.setItem('auth_token', data.token);
        navigate('/dashboard');
      } else {
        setError('Unexpected error occurred.');
      }
    } catch (err: any) {
      setError('Network error. Please try again.');
    }
    
    setLoading(false);
  };

  const handleGoogleAuth = async () => {
    setError("Google auth not supported in custom auth implementation yet");
  };

  return (
    <div className="min-h-screen flex items-center justify-center bg-dark p-4">
      <div className="glass-card w-full max-w-md">
        <h2 className="text-2xl font-bold mb-6 text-center tracking-wide">Welcome Back</h2>
        {error && <div className="bg-red-500/10 border border-red-500 text-red-500 p-3 rounded mb-4 text-sm">{error}</div>}
        <form onSubmit={handleLogin} className="space-y-4">
          <div>
            <label className="block text-sm text-gray-400 mb-1">Email</label>
            <input type="email" required className="input-field" value={email} onChange={(e) => setEmail(e.target.value)} />
          </div>
          <div className="relative">
            <label className="block text-sm text-gray-400 mb-1">Password</label>
            <input type={showPassword ? "text" : "password"} required className="input-field pr-10" value={password} onChange={(e) => setPassword(e.target.value)} />
            <button type="button" onClick={() => setShowPassword(!showPassword)} className="absolute right-3 top-8 text-gray-400">
              {showPassword ? <EyeOff size={18} /> : <Eye size={18} />}
            </button>
          </div>
          <button type="submit" disabled={loading} className="btn-primary w-full mt-4">
            {loading ? 'Signing in...' : 'Sign In'}
          </button>
        </form>
        <div className="mt-4">
          <button onClick={handleGoogleAuth} className="btn-secondary w-full flex justify-center items-center gap-2">
            Continue with Google
          </button>
        </div>
        <div className="mt-6 text-center text-sm text-gray-400">
          Don't have an account? <Link to="/register" className="text-emerald hover:underline">Register</Link>
        </div>
      </div>
    </div>
  );
};

export default Login;
