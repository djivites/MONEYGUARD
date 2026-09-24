import React, { useState } from 'react';
import { useAuth } from '../../context/AuthContext';
import { Link } from 'react-router-dom';
import ProtectedValue from '../../components/ProtectedValue';
import { Shield, Eye, EyeOff, LogOut } from 'lucide-react';

const Dashboard = () => {
  const { user, signOut } = useAuth();
  const [privacyMode, setPrivacyMode] = useState(false);

  return (
    <div className="min-h-screen bg-dark">
      <nav className="border-b border-gray-800 bg-graphite/50 p-4 flex justify-between items-center">
        <div className="text-xl font-bold tracking-widest text-emerald">MONEYGUARD</div>
        <div className="flex items-center gap-6">
          <button onClick={() => setPrivacyMode(!privacyMode)} className="text-gray-400 hover:text-white">
            {privacyMode ? <EyeOff size={20} /> : <Eye size={20} />}
          </button>
          <Link to="/security" className="text-gray-400 hover:text-white"><Shield size={20} /></Link>
          <button onClick={signOut} className="text-gray-400 hover:text-red-400"><LogOut size={20} /></button>
        </div>
      </nav>

      <main className="container mx-auto px-4 py-8">
        <div className="flex justify-between items-center mb-8">
          <h1 className="text-2xl font-semibold">Welcome, {user?.user_metadata?.full_name || 'User'}</h1>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-3 gap-6 mb-8">
          <div className="glass-card">
            <h2 className="text-sm text-gray-400 mb-2">Total Balance</h2>
            <div className="text-3xl font-bold">
              <ProtectedValue value="₹1,42,500" hidden={privacyMode} />
            </div>
          </div>
          
          <Link to="/security" className="glass-card flex flex-col justify-between hover:border-emerald/50 transition-colors cursor-pointer">
            <h2 className="text-sm text-gray-400 mb-2">Security Center</h2>
            <div className="flex items-center gap-2 text-emerald">
              <Shield size={24} />
              <span className="font-semibold">Account Protected</span>
            </div>
          </Link>
          
          <Link to="/vault" className="glass-card flex flex-col justify-between hover:border-emerald/50 transition-colors cursor-pointer">
            <h2 className="text-sm text-gray-400 mb-2">Secure Vault</h2>
            <div className="text-xl font-semibold text-gray-200">0 Items Protected</div>
          </Link>
        </div>
      </main>
    </div>
  );
};

export default Dashboard;
