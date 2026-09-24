import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowLeft } from 'lucide-react';

const Permissions = () => {
  const [permissions, setPermissions] = useState({
    financial: false,
    documents: false,
    sms: false,
    analytics: true
  });

  const togglePermission = (key: keyof typeof permissions) => {
    setPermissions(prev => ({ ...prev, [key]: !prev[key] }));
  };

  return (
    <div className="min-h-screen bg-dark">
      <nav className="border-b border-gray-800 bg-graphite/50 p-4">
        <Link to="/security" className="text-gray-400 hover:text-white flex items-center gap-2 w-fit">
          <ArrowLeft size={20} /> Back to Security
        </Link>
      </nav>

      <main className="container mx-auto px-4 py-8 max-w-3xl">
        <h1 className="text-3xl font-bold mb-8">Data Permissions</h1>
        <p className="text-gray-400 mb-8">Control what data MONEYGUARD can access. You can revoke these permissions at any time.</p>

        <div className="space-y-4">
          {[
            { key: 'financial', title: 'Financial Data', desc: 'Allow access to connected bank accounts for analysis.' },
            { key: 'documents', title: 'Documents', desc: 'Allow processing of uploaded bills and receipts.' },
            { key: 'sms', title: 'SMS Data', desc: 'Allow parsing of financial SMS exports (Web-only implementation).' },
            { key: 'analytics', title: 'Analytics', desc: 'Allow anonymous usage data to improve the app.' }
          ].map((perm) => (
            <div key={perm.key} className="glass-card flex justify-between items-center">
              <div>
                <h3 className="font-semibold text-lg">{perm.title}</h3>
                <p className="text-sm text-gray-400">{perm.desc}</p>
                <div className={`text-xs mt-2 font-medium ${permissions[perm.key as keyof typeof permissions] ? 'text-emerald' : 'text-gray-500'}`}>
                  {permissions[perm.key as keyof typeof permissions] ? 'Allowed' : 'Not Connected'}
                </div>
              </div>
              <button 
                onClick={() => togglePermission(perm.key as keyof typeof permissions)}
                className={`btn-secondary text-sm ${permissions[perm.key as keyof typeof permissions] ? 'border-emerald text-emerald' : ''}`}
              >
                {permissions[perm.key as keyof typeof permissions] ? 'Revoke' : 'Manage'}
              </button>
            </div>
          ))}
        </div>
      </main>
    </div>
  );
};

export default Permissions;
