import { useEffect, useState } from 'react';
import { getToken, setToken } from './api.js';
import Login from './Login.jsx';
import Dashboard from './Dashboard.jsx';
import PayCycle from './PayCycle.jsx';
import Expenses from './Expenses.jsx';
import Budgets from './Budgets.jsx';
import Categories from './Categories.jsx';
import Rules from './Rules.jsx';
import Import from './Import.jsx';
import Settings from './Settings.jsx';

const TABS = {
  'Pay cycle': PayCycle,
  Dashboard,
  Expenses,
  Budgets,
  Categories,
  Rules,
  Import,
  Settings,
};

export default function App() {
  const [token, setTokenState] = useState(getToken());
  const [username, setUsername] = useState(localStorage.getItem('et_user') || '');
  const [tab, setTab] = useState('Pay cycle');

  useEffect(() => {
    const onLogout = () => setTokenState(null);
    window.addEventListener('et-logout', onLogout);
    return () => window.removeEventListener('et-logout', onLogout);
  }, []);

  const handleLogin = ({ token, username }) => {
    setToken(token);
    localStorage.setItem('et_user', username);
    setUsername(username);
    setTokenState(token);
  };

  const logout = () => {
    setToken(null);
    setTokenState(null);
  };

  if (!token) return <Login onLogin={handleLogin} />;

  const Page = TABS[tab];
  return (
    <div className="app">
      <header className="topbar">
        <h1>Expense Tracker</h1>
        <nav>
          {Object.keys(TABS).map((name) => (
            <button key={name} className={name === tab ? 'tab active' : 'tab'} onClick={() => setTab(name)}>
              {name}
            </button>
          ))}
        </nav>
        <div className="user">
          <span>{username}</span>
          <button className="link" onClick={logout}>Log out</button>
        </div>
      </header>
      <main>
        <Page />
      </main>
    </div>
  );
}
