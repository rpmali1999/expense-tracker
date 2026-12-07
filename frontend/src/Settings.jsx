import { useState } from 'react';
import { api } from './api.js';

export default function Settings() {
  const [confirm, setConfirm] = useState('');
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const erase = async (scope, label) => {
    setError('');
    setMessage('');
    if (confirm.trim() !== 'DELETE') {
      setError('Type DELETE in the box first.');
      return;
    }
    if (!window.confirm(`${label}\n\nThis cannot be undone. Continue?`)) return;
    setBusy(true);
    try {
      const r = await api('/data/erase', { method: 'POST', body: { scope, confirm } });
      setMessage(
        scope === 'transactions'
          ? `Done. ${r.transactions} transactions deleted.`
          : `Done. ${r.transactions} transactions, ${r.budgets} budgets and ${r.rules} rules deleted. Categories were reset.`,
      );
      setConfirm('');
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="stack">
      <div className="card stack">
        <h2>Erase data</h2>
        <p className="muted small">
          This deletes your data from this app only (your login stays). It does not touch your bank. Everything you
          erase is gone for good, so keep a copy of the <strong>data</strong> folder first if you might need it.
        </p>
        <label>
          Type <strong>DELETE</strong> to unlock the buttons
          <input value={confirm} onChange={(e) => setConfirm(e.target.value)} autoComplete="off" />
        </label>
        <div className="row wrap">
          <button disabled={busy} onClick={() => erase('transactions', 'Delete ALL transactions (incoming and outgoing)?')}>
            Delete all transactions
          </button>
          <button className="danger-text" disabled={busy}
                  onClick={() => erase('everything', 'Erase EVERYTHING: transactions, budgets, rules and categories?')}>
            Erase everything
          </button>
        </div>
        <ul className="muted small">
          <li><strong>Delete all transactions</strong>: removes every incoming and outgoing entry. Categories, budgets and rules stay.</li>
          <li><strong>Erase everything</strong>: also removes budgets and rules, and resets categories to the standard list.</li>
        </ul>
        {message && <p className="in">{message}</p>}
        {error && <p className="error">{error}</p>}
      </div>
    </div>
  );
}
