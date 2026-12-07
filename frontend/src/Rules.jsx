import { useCallback, useEffect, useState } from 'react';
import { api } from './api.js';

export default function Rules() {
  const [rules, setRules] = useState([]);
  const [categories, setCategories] = useState([]);
  const [keyword, setKeyword] = useState('');
  const [categoryName, setCategoryName] = useState('');
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');

  const load = useCallback(() => {
    api('/rules').then(setRules).catch((e) => setError(e.message));
    api('/categories')
      .then((list) => {
        setCategories(list);
        setCategoryName((c) => c || (list[0] ? list[0].name : ''));
      })
      .catch((e) => setError(e.message));
  }, []);

  useEffect(load, [load]);

  const run = async (action) => {
    setError('');
    setMessage('');
    try {
      await action();
      load();
    } catch (err) {
      setError(err.message);
    }
  };

  const add = (e) => {
    e.preventDefault();
    run(async () => {
      await api('/rules', { method: 'POST', body: { keyword, categoryName } });
      setKeyword('');
      setMessage('Rule added. Click "Apply to Other entries" to fix the entries you already have.');
    });
  };

  const apply = () =>
    run(async () => {
      const r = await api('/rules/apply', { method: 'POST' });
      setMessage(`${r.changed} entries moved out of "Other".`);
    });

  return (
    <div className="stack">
      <form className="card form-grid" onSubmit={add}>
        <h2 className="span-all">Category rules</h2>
        <p className="muted small span-all">
          If an imported description contains the word, the entry goes into that category. Example: word "ramesh
          store" → Groceries. Your rules are checked first, then the built-in guesses (Swiggy → Food, Petrol →
          Transport, Netflix → Entertainment…). Anything unmatched stays in "Other".
        </p>
        <label>
          Word in description
          <input value={keyword} maxLength={100} onChange={(e) => setKeyword(e.target.value)} required />
        </label>
        <label>
          Category
          <input list="rule-cats" value={categoryName} maxLength={50}
                 onChange={(e) => setCategoryName(e.target.value)} required />
          <datalist id="rule-cats">
            {categories.map((c) => <option key={c.id} value={c.name} />)}
          </datalist>
        </label>
        <div className="span-all row">
          <button className="primary">Add rule</button>
          <button type="button" onClick={apply}>Apply to Other entries</button>
        </div>
        {message && <p className="in span-all">{message}</p>}
        {error && <p className="error span-all">{error}</p>}
      </form>

      <div className="card">
        <table>
          <thead><tr><th>If description contains</th><th>Category</th><th /></tr></thead>
          <tbody>
            {rules.map((r) => (
              <tr key={r.id}>
                <td>{r.keyword}</td>
                <td>{r.categoryName}</td>
                <td className="actions">
                  <button className="link danger-text" onClick={() => run(() => api(`/rules/${r.id}`, { method: 'DELETE' }))}>
                    Delete
                  </button>
                </td>
              </tr>
            ))}
            {rules.length === 0 && <tr><td colSpan="3" className="muted">No rules yet.</td></tr>}
          </tbody>
        </table>
      </div>
    </div>
  );
}
