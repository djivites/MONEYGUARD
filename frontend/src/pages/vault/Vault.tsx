import React from 'react';
import { Link } from 'react-router-dom';
import { ArrowLeft, Lock, Plus } from 'lucide-react';

const Vault = () => {
  return (
    <div className="min-h-screen bg-dark">
      <nav className="border-b border-gray-800 bg-graphite/50 p-4">
        <Link to="/dashboard" className="text-gray-400 hover:text-white flex items-center gap-2 w-fit">
          <ArrowLeft size={20} /> Back to Dashboard
        </Link>
      </nav>

      <main className="container mx-auto px-4 py-8 max-w-4xl">
        <div className="flex justify-between items-center mb-8">
          <h1 className="text-3xl font-bold flex items-center gap-3">
            <Lock className="text-emerald" size={32} /> Secure Vault
          </h1>
          <button className="btn-primary flex items-center gap-2">
            <Plus size={20} /> Add Secure Record
          </button>
        </div>

        <div className="glass-card text-center py-16">
          <Lock className="mx-auto text-gray-600 mb-4" size={48} />
          <h2 className="text-xl font-semibold mb-2">No protected records yet</h2>
          <p className="text-gray-400 max-w-md mx-auto">
            Your sensitive financial information is protected. Add bank statements, receipts, or insurance documents here.
          </p>
        </div>
      </main>
    </div>
  );
};

export default Vault;
