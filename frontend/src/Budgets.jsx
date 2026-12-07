import { useCallback, useEffect, useState } from 'react';
import { api, currentMonth, money } from './api.js';

export default function Budgets() {
  const [categories, setCategories] = useState([]);
  const [statuses, setStatuses] = useState([]);
  const [categoryId, setCategoryId] = useState('');
  const [limit, setLimit] = useState('');
  const [error, setError] = useState('');
  const month = currentMonth();

  const load = useCallback(() => {
    api('/budgets/status', { params: { month } })
      .then(setStatuses)
      .catch((e) => setError(e.message));
  }, [month]);

  useEffect(() => {
    api('/categories')
      .then((list) => {
        setCategories(list);
        if (list.length) setCategoryId(String(list[0].id));
      })
      .catch((e) => setError(e.message));
    load();
  }, [load]);

  const save = async (e) => {
    e.preventDefault();
    setError('');
    try {
      await api('/budgets', {
        method: 'POST',
        body: { categoryId: Number(categoryId), monthlyLimit: Number(limit) },
      });
      setLimit('');
      load();
    } catch (err) {
      setError(err.message);
    }
  };

  const remove = async (id) => {
    try {
      await api(`/budgets/${id}`, { method: 'DELETE' });
      load();
    } catch (err) {
      setError(err.message);
    }
  };

  return (
    <div className="stack">
      <form className="card row wrap" onSubmit={save}>
        <h2 className="span-all">Monthly budgets</h2>
        <select value={categoryId} onChange={(e) => setCategoryId(e.target.value)} required>
          {categories.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
        </select>
        <input type="number" step="0.01" min="0.01" placeholder="Monthly limit" value={limit}
               onChange={(e) => setLimit(e.target.value)} required />
        <button className="primary">Set budget</button>
        <p className="muted small span-all">Setting a budget for a category that already has one updates its limit.</p>
      </form>

      {error && <p className="error">{error}</p>}

      <div className="card">
        <h3>Progress for {month}</h3>
        {statuses.length === 0 && <p className="muted">No budgets yet.</p>}
        {statuses.map((b) => (
          <div key={b.budgetId} className="budget">
            <div className="row between">
              <strong>{b.categoryName}</strong>
              <span className={`badge ${b.status.toLowerCase()}`}>{b.status}</span>
            </div>
            <div className="bar-track">
              <div className={`bar-fill ${b.status.toLowerCase()}`}
                   style={{ width: `${Math.min(100, b.percentUsed)}%` }} />
            </div>
            <div className="row between small muted">
              <span>{money(b.spent)} of {money(b.monthlyLimit)} ({b.percentUsed}%)</span>
              <button className="link danger-text" onClick={() => remove(b.budgetId)}>Remove</button>
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}
