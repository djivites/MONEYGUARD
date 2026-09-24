import React, { useState, useEffect } from 'react';
import { Lock } from 'lucide-react';
import { supabase } from '../lib/supabase';

const TIMEOUT_MS = 5 * 60 * 1000; // 5 minutes default

const LockScreen = () => {
  const [isLocked, setIsLocked] = useState(false);
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    let timeoutId: NodeJS.Timeout;

    const resetTimer = () => {
      if (!isLocked) {
        clearTimeout(timeoutId);
        timeoutId = setTimeout(() => setIsLocked(true), TIMEOUT_MS);
      }
    };

    window.addEventListener('mousemove', resetTimer);
    window.addEventListener('keydown', resetTimer);
    window.addEventListener('scroll', resetTimer);
    
    resetTimer();

    return () => {
      clearTimeout(timeoutId);
      window.removeEventListener('mousemove', resetTimer);
      window.removeEventListener('keydown', resetTimer);
      window.removeEventListener('scroll', resetTimer);
    };
  }, [isLocked]);

  const handleUnlock = async (e: React.FormEvent) => {
    e.preventDefault();
    setLoading(true);
    setError('');
    
    // Validate password with current user email
    const { data: { user } } = await supabase.auth.getUser();
    if (user && user.email) {
      const { error } = await supabase.auth.signInWithPassword({
        email: user.email,
        password: password
      });
      
      if (error) {
        setError('Invalid password');
      } else {
        setIsLocked(false);
        setPassword('');
      }
    } else {
      setError('User not found. Please refresh.');
    }
    setLoading(false);
  };

  if (!isLocked) return null;

  return (
    <div className="fixed inset-0 z-50 bg-dark/95 backdrop-blur-xl flex flex-col items-center justify-center p-4">
      <div className="glass-card w-full max-w-md text-center">
        <Lock className="mx-auto text-emerald mb-6" size={48} />
        <h2 className="text-2xl font-bold mb-2">Session Locked</h2>
        <p className="text-gray-400 mb-8">Please enter your password to continue</p>
        
        {error && <div className="text-red-500 mb-4 text-sm">{error}</div>}
        
        <form onSubmit={handleUnlock} className="space-y-4">
          <input
            type="password"
            className="input-field text-center"
            placeholder="Password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            required
          />
          <button type="submit" disabled={loading} className="btn-primary w-full">
            {loading ? 'Unlocking...' : 'Unlock'}
          </button>
        </form>
      </div>
    </div>
  );
};

export default LockScreen;
