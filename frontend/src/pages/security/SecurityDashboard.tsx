import React, { useState } from 'react';
import { useAuth } from '../../context/AuthContext';
import { Link, useNavigate } from 'react-router-dom';
import { Shield, Lock, AlertTriangle, ArrowLeft } from 'lucide-react';
import { supabase } from '../../lib/supabase';

const SecurityDashboard = () => {
  const { user, signOut } = useAuth();
  const navigate = useNavigate();
  const [deleting, setDeleting] = useState(false);

  const handleDeleteAccount = async () => {
    if (window.confirm('Are you sure you want to delete your account? This action cannot be undone.')) {
      setDeleting(true);
      // In a real implementation, this would call a secure edge function or backend endpoint
      alert('Account deletion initiated (Mock)');
      await signOut();
      navigate('/');
      setDeleting(false);
    }
  };

  return (
    <div className="min-h-screen bg-dark pb-10">
      <nav className="border-b border-gray-800 bg-graphite/50 p-4">
        <Link to="/dashboard" className="text-gray-400 hover:text-white flex items-center gap-2 w-fit">
          <ArrowLeft size={20} /> Back to Dashboard
        </Link>
      </nav>

      <main className="container mx-auto px-4 py-8 max-w-4xl">
        <h1 className="text-3xl font-bold mb-8 flex items-center gap-3">
          <Shield className="text-emerald" size={32} /> Security Center
        </h1>

        <div className="space-y-6">
          <section className="glass-card">
            <h2 className="text-xl font-semibold mb-4 border-b border-gray-800 pb-2">Account Security</h2>
            <div className="space-y-4">
              <div className="flex justify-between items-center">
                <div>
                  <div className="font-medium">Authentication Status</div>
                  <div className="text-sm text-gray-400">Authenticated via {user?.app_metadata?.provider || 'Email'}</div>
                </div>
                <div className="text-emerald text-sm font-semibold px-2 py-1 bg-emerald/10 rounded">Protected</div>
              </div>
              <div className="flex justify-between items-center">
                <div>
                  <div className="font-medium">Active Session</div>
                  <div className="text-sm text-gray-400">Current device</div>
                </div>
                <button onClick={signOut} className="btn-secondary text-sm">Sign Out</button>
              </div>
            </div>
          </section>

          <section className="glass-card">
            <h2 className="text-xl font-semibold mb-4 border-b border-gray-800 pb-2">Security Controls</h2>
            <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
              <Link to="/permissions" className="bg-dark p-4 rounded-lg border border-gray-800 hover:border-gray-600 transition-colors">
                <div className="font-medium mb-1">Data Permissions</div>
                <div className="text-sm text-gray-400">Manage what MONEYGUARD can access</div>
              </Link>
              <Link to="/vault" className="bg-dark p-4 rounded-lg border border-gray-800 hover:border-gray-600 transition-colors">
                <div className="font-medium mb-1">Secure Vault</div>
                <div className="text-sm text-gray-400">Manage your protected documents</div>
              </Link>
            </div>
          </section>

          <section className="glass-card border-red-900/50">
            <h2 className="text-xl font-semibold mb-4 border-b border-gray-800 pb-2 text-red-500 flex items-center gap-2">
              <AlertTriangle size={20} /> Danger Zone
            </h2>
            <div className="flex justify-between items-center">
              <div>
                <div className="font-medium">Delete Account</div>
                <div className="text-sm text-gray-400">Permanently delete your account and all data</div>
              </div>
              <button 
                onClick={handleDeleteAccount}
                disabled={deleting}
                className="bg-red-500/10 hover:bg-red-500/20 text-red-500 border border-red-500/50 font-medium py-2 px-4 rounded-lg transition-colors"
              >
                {deleting ? 'Deleting...' : 'Delete Account'}
              </button>
            </div>
          </section>

          <div className="text-center text-sm text-gray-500 mt-8 space-y-2">
            <p>✓ Your data is protected by authentication</p>
            <p>✓ Financial records are isolated per user</p>
            <p>✓ MONEYGUARD never requires your UPI PIN, OTP or CVV</p>
          </div>
        </div>
      </main>
    </div>
  );
};

export default SecurityDashboard;
