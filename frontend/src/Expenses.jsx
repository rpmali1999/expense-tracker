import { useCallback, useEffect, useMemo, useState } from 'react';
import { api, money, today } from './api.js';

const SORTS = [
  { value: 'date-desc', label: 'Date (newest first)' },
  { value: 'date-asc', label: 'Date (oldest first)' },
  { value: 'amount-desc', label: 'Amount (high to low)' },
  { value: 'amount-asc', label: 'Amount (low to high)' },
  { value: 'category-asc', label: 'Category (A to Z)' },
  { value: 'category-desc', label: 'Category (Z to A)' },
];

function sortEntries(list, sort) {
  const [key, dir] = sort.split('-');
  const sign = dir === 'asc' ? 1 : -1;
  return [...list].sort((a, b) => {
    let result;
    if (key === 'amount') result = Number(a.amount) - Number(b.amount);
    else if (key === 'category') result = a.categoryName.localeCompare(b.categoryName);
    else result = a.date.localeCompare(b.date);
    if (result === 0) result = a.date.localeCompare(b.date) || a.id - b.id; // steady order for ties
    return result * sign;
  });
}

const emptyForm = () => ({ amount: '', description: '', date: today(), categoryId: '', type: 'EXPENSE' });

export default function Expenses() {
  const [categories, setCategories] = useState([]);
  const [expenses, setExpenses] = useState([]);
  const [filters, setFilters] = useState({ categoryId: '', from: '', to: '', type: '' });
  const [form, setForm] = useState(emptyForm());
  const [editingId, setEditingId] = useState(null);
  const [error, setError] = useState('');
  const [sort, setSort] = useState('date-desc');

  const load = useCallback(() => {
    api('/expenses', { params: filters })
      .then(setExpenses)
      .catch((e) => setError(e.message));
  }, [filters]);

  useEffect(() => {
    api('/categories')
      .then((list) => {
        setCategories(list);
        setForm((f) => (f.categoryId || !list.length ? f : { ...f, categoryId: String(list[0].id) }));
      })
      .catch((e) => setError(e.message));
  }, []);

  useEffect(load, [load]);

  const save = async (e) => {
    e.preventDefault();
    setError('');
    try {
      const body = {
        amount: Number(form.amount),
        description: form.description,
        date: form.date,
        categoryId: Number(form.categoryId),
        type: form.type,
      };
      if (editingId) await api(`/expenses/${editingId}`, { method: 'PUT', body });
      else await api('/expenses', { method: 'POST', body });
      setEditingId(null);
      setForm({ ...emptyForm(), categoryId: form.categoryId, type: form.type });
      load();
    } catch (err) {
      setError(err.message);
    }
  };

  const edit = (x) => {
    setEditingId(x.id);
    setForm({
      amount: String(x.amount),
      description: x.description || '',
      date: x.date,
      categoryId: String(x.categoryId),
      type: x.type || 'EXPENSE',
    });
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  const remove = async (id) => {
    if (!window.confirm('Delete this entry?')) return;
    try {
      await api(`/expenses/${id}`, { method: 'DELETE' });
      load();
    } catch (err) {
      setError(err.message);
    }
  };

  const sorted = useMemo(() => sortEntries(expenses, sort), [expenses, sort]);

  // Clicking a column heading sorts by it; clicking again flips the direction.
  const clickHeader = (key) => {
    const [currentKey, currentDir] = sort.split('-');
    setSort(`${key}-${currentKey === key && currentDir === 'desc' ? 'asc' : 'desc'}`);
  };
  const arrow = (key) => {
    const [currentKey, currentDir] = sort.split('-');
    return currentKey === key ? (currentDir === 'asc' ? ' ▲' : ' ▼') : '';
  };

  const totalOut = expenses.filter((x) => x.type !== 'INCOME').reduce((sum, x) => sum + Number(x.amount), 0);
  const totalIn = expenses.filter((x) => x.type === 'INCOME').reduce((sum, x) => sum + Number(x.amount), 0);

  return (
    <div className="stack">
      <form className="card form-grid" onSubmit={save}>
        <h2 className="span-all">{editingId ? 'Edit entry' : 'Add entry'}</h2>
        <label>
          Type
          <select value={form.type} onChange={(e) => setForm({ ...form, type: e.target.value })}>
            <option value="EXPENSE">Outgoing (expense)</option>
            <option value="INCOME">Incoming (income)</option>
          </select>
        </label>
        <label>
          Amount
          <input type="number" step="0.01" min="0.01" value={form.amount}
                 onChange={(e) => setForm({ ...form, amount: e.target.value })} required />
        </label>
        <label>
          Date
          <input type="date" value={form.date} onChange={(e) => setForm({ ...form, date: e.target.value })} required />
        </label>
        <label>
          Category
          <select value={form.categoryId} onChange={(e) => setForm({ ...form, categoryId: e.target.value })} required>
            {categories.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
          </select>
        </label>
        <label>
          Description
          <input value={form.description} maxLength={255}
                 onChange={(e) => setForm({ ...form, description: e.target.value })} />
        </label>
        <div className="span-all row">
          <button className="primary">{editingId ? 'Save changes' : 'Add'}</button>
          {editingId && (
            <button type="button" onClick={() => { setEditingId(null); setForm(emptyForm()); }}>Cancel</button>
          )}
        </div>
      </form>

      {error && <p className="error">{error}</p>}

      <div className="card">
        <div className="row wrap">
          <select value={filters.type} onChange={(e) => setFilters({ ...filters, type: e.target.value })}>
            <option value="">Incoming and outgoing</option>
            <option value="EXPENSE">Outgoing only</option>
            <option value="INCOME">Incoming only</option>
          </select>
          <select value={filters.categoryId} onChange={(e) => setFilters({ ...filters, categoryId: e.target.value })}>
            <option value="">All categories</option>
            {categories.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
          </select>
          <label className="inline">From <input type="date" value={filters.from}
                 onChange={(e) => setFilters({ ...filters, from: e.target.value })} /></label>
          <label className="inline">To <input type="date" value={filters.to}
                 onChange={(e) => setFilters({ ...filters, to: e.target.value })} /></label>
          <label className="inline">Sort by&nbsp;
            <select value={sort} onChange={(e) => setSort(e.target.value)}>
              {SORTS.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
            </select>
          </label>
          <span className="grow" />
          <span className="in">In {money(totalIn)}</span>
          <strong>Out {money(totalOut)}</strong>
        </div>

        <table>
          <thead>
            <tr>
              <th className="sortable" onClick={() => clickHeader('date')}>Date{arrow('date')}</th>
              <th className="sortable" onClick={() => clickHeader('category')}>Category{arrow('category')}</th>
              <th>Description</th>
              <th className="num sortable" onClick={() => clickHeader('amount')}>Amount{arrow('amount')}</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {sorted.map((x) => (
              <tr key={x.id}>
                <td>{x.date}</td>
                <td>{x.categoryName}</td>
                <td>{x.description}</td>
                <td className={x.type === 'INCOME' ? 'num in' : 'num'}>
                  {x.type === 'INCOME' ? '+' : '−'}{money(x.amount)}
                </td>
                <td className="actions">
                  <button className="link" onClick={() => edit(x)}>Edit</button>
                  <button className="link danger-text" onClick={() => remove(x.id)}>Delete</button>
                </td>
              </tr>
            ))}
            {expenses.length === 0 && (
              <tr><td colSpan="5" className="muted">No entries found.</td></tr>
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}
