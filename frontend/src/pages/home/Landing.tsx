import React from 'react';
import { Link } from 'react-router-dom';
import { Shield, Activity, Lock, Bell } from 'lucide-react';

const Landing = () => {
  return (
    <div className="min-h-screen bg-dark">
      <nav className="container mx-auto px-6 py-4 flex justify-between items-center border-b border-gray-800">
        <div className="text-xl font-bold tracking-widest text-emerald">MONEYGUARD</div>
        <div className="space-x-4">
          <Link to="/login" className="btn-secondary">Sign In</Link>
          <Link to="/register" className="btn-primary">Get Started</Link>
        </div>
      </nav>

      <main className="container mx-auto px-6 py-20 text-center">
        <h1 className="text-5xl md:text-7xl font-bold mb-6 tracking-tight">
          Your Autonomous AI<br/>
          <span className="text-emerald">Financial Companion</span>
        </h1>
        <p className="text-xl text-gray-400 mb-12 max-w-2xl mx-auto">
          Understand your money. Protect your money. Plan your future.
        </p>
        
        <div className="flex justify-center gap-4 mb-20">
          <Link to="/register" className="btn-primary text-lg px-8 py-3">Get Started</Link>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-6 text-left">
          {[
            { icon: <Activity className="text-emerald" />, title: 'Smart Financial Intelligence', desc: 'AI-driven insights.' },
            { icon: <Shield className="text-emerald" />, title: 'Security First', desc: 'Bank-grade protection.' },
            { icon: <Lock className="text-emerald" />, title: 'Secure Vault', desc: 'Protect sensitive docs.' },
            { icon: <Bell className="text-emerald" />, title: 'Smart Alerts', desc: 'Stay informed.' }
          ].map((feature, i) => (
            <div key={i} className="glass-card">
              <div className="mb-4">{feature.icon}</div>
              <h3 className="text-lg font-semibold mb-2">{feature.title}</h3>
              <p className="text-gray-400 text-sm">{feature.desc}</p>
            </div>
          ))}
        </div>
      </main>
    </div>
  );
};

export default Landing;
