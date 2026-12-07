import { useCallback, useEffect, useState } from 'react';
import { api } from './api.js';

export default function Categories() {
  const [categories, setCategories] = useState([]);
  const [name, setName] = useState('');
  const [error, setError] = useState('');

  const load = useCallback(() => {
    api('/categories')
      .then(setCategories)
      .catch((e) => setError(e.message));
  }, []);

  useEffect(load, [load]);

  const run = async (action) => {
    setError('');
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
      await api('/categories', { method: 'POST', body: { name } });
      setName('');
    });
  };

  const rename = (c) => {
    const next = window.prompt('New name', c.name);
    if (next && next.trim() && next.trim() !== c.name) {
      run(() => api(`/categories/${c.id}`, { method: 'PUT', body: { name: next } }));
    }
  };

  const remove = (c) => {
    if (window.confirm(`Delete "${c.name}"?`)) {
      run(() => api(`/categories/${c.id}`, { method: 'DELETE' }));
    }
  };

  return (
    <div className="stack">
      <form className="card row" onSubmit={add}>
        <input placeholder="New category" value={name} maxLength={50}
               onChange={(e) => setName(e.target.value)} required />
        <button className="primary">Add</button>
      </form>

      {error && <p className="error">{error}</p>}

      <div className="card">
        <table>
          <tbody>
            {categories.map((c) => (
              <tr key={c.id}>
                <td>{c.name}</td>
                <td className="actions">
                  <button className="link" onClick={() => rename(c)}>Rename</button>
                  <button className="link danger-text" onClick={() => remove(c)}>Delete</button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        <p className="muted small">A category with expenses can't be deleted until those are moved or removed.</p>
      </div>
    </div>
  );
}
