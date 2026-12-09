import { useEffect, useState } from 'react';
import {
  Bar, BarChart, CartesianGrid, Cell, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis,
} from 'recharts';
import { api, money } from './api.js';
import { downloadCsv, fixed, percent } from './exportCsv.js';

const COLORS = ['#2f6fed', '#2e9e6b', '#d98a00', '#d64545', '#8a5cf6', '#14a3b8', '#e0559b', '#7a8599'];
const compact = (v) => (v >= 1000 ? `${Math.round(v / 100) / 10}k` : String(v));

const nice = (iso) =>
  new Date(`${iso}T00:00:00`).toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' });

const monthName = (iso) =>
  new Date(`${iso}T00:00:00`).toLocaleDateString('en-IN', { month: 'long', year: 'numeric' });

export default function PayCycle() {
  const [start, setStart] = useState('');
  const [data, setData] = useState(null);
  const [error, setError] = useState('');
  const [account, setAccount] = useState(null);

  useEffect(() => {
    api('/summary/balance').then(setAccount).catch(() => setAccount(null));
  }, []);

  useEffect(() => {
    api('/summary/cycle', { params: { start } })
      .then(setData)
      .catch((e) => setError(e.message));
  }, [start]);

  if (error) return <p className="error">{error}</p>;
  if (!data) return <p className="muted">Loading…</p>;

  if (!data.start) {
    return (
      <div className="card stack">
        <h2>Pay cycle</h2>
        <p>
          No incoming money found yet. Add your salary in the <strong>Expenses</strong> tab with Type set to
          <strong> Incoming</strong>, or import your bank statement. The pay cycle then starts on the day the
          salary comes in.
        </p>
        <p className="muted small">
          The biggest incoming entry of each month is treated as the salary. To choose differently, give the salary
          entry the category <strong>Salary</strong> (Edit it in the Expenses tab, or use a rule in the Rules tab).
        </p>
      </div>
    );
  }

  const salary = Number(data.salary);
  const otherIncoming = Number(data.otherIncoming);
  const spent = Number(data.spent);
  const remaining = Number(data.remaining);
  const available = salary + otherIncoming;
  const usedPercent = available > 0 ? Math.round((spent / available) * 100) : 0;
  const perDay = spent / Math.max(data.days, 1);
  const categoryData = data.byCategory.map((c) => ({ name: c.categoryName, value: Number(c.total) }));
  const dailyData = data.daily.map((d) => ({ day: d.date.slice(8), total: Number(d.total) }));

  const exportCsv = () => {
    const rows = [
      ['Salary month', `${data.start} to ${data.end}`],
      ['Salary received', fixed(salary)],
      ['Other incoming', fixed(otherIncoming)],
      ['Spent', fixed(spent)],
      ['Left', fixed(remaining)],
    ];
    if (account && account.balance != null) rows.push([`Account balance as of ${account.asOf}`, fixed(account.balance)]);
    rows.push([], ['Category', 'Amount', '% of spending', '% of salary']);
    data.byCategory.forEach((c) =>
      rows.push([c.categoryName, fixed(c.total), percent(c.total, spent), percent(c.total, available)]));
    rows.push(['Total spent', fixed(spent), '100.0', percent(spent, available)]);
    downloadCsv(`budget-${data.start}.csv`, rows);
  };

  return (
    <div className="stack">
      <div className="row between wrap">
        <h2>Salary month</h2>
        <label className="inline">
          Month&nbsp;
          <select value={data.start} onChange={(e) => setStart(e.target.value)}>
            {[...data.cycleStarts].reverse().map((s) => (
              <option key={s} value={s}>{monthName(s)} (salary on {nice(s)})</option>
            ))}
          </select>
        </label>
        <button onClick={exportCsv}>Export to Excel</button>
      </div>
      <div className="card">
        <p className="big in">{money(salary)}</p>
        <p>
          received in {monthName(data.start)} on {nice(data.start)}. Everything below is what you spent from that day
          {data.open ? ' until today' : ` until ${nice(data.end)}, the day before the next salary`}.
        </p>
      </div>

      <div className="kpis">
        <div className="card">
          <p className="muted small">Received</p>
          <p className="big in">{money(salary)}</p>
          {otherIncoming > 0 && <p className="muted small">+ {money(otherIncoming)} other incoming</p>}
        </div>
        <div className="card">
          <p className="muted small">Spent since salary</p>
          <p className="big">{money(spent)}</p>
          <p className="muted small">{usedPercent}% used · {money(perDay)} per day</p>
        </div>
        <div className="card">
          <p className="muted small">Left from salary</p>
          <p className={remaining >= 0 ? 'big in' : 'big up'}>{remaining < 0 ? '−' : ''}{money(Math.abs(remaining))}</p>
        </div>
        {account && account.balance != null && (
          <div className="card">
            <p className="muted small">Account balance</p>
            <p className="big">{money(account.balance)}</p>
            <p className="muted small">as of {nice(account.asOf)}</p>
            {account.estimated && (
              <p className="muted small">statement balance + entries added after it</p>
            )}
          </div>
        )}
        <div className="card">
          <p className="muted small">Transactions</p>
          <p className="big">{data.count}</p>
        </div>
      </div>

      <div className="charts">
        <div className="card">
          <h3>Where the salary went</h3>
          {categoryData.length === 0 ? (
            <p className="muted">No spending in this cycle yet.</p>
          ) : (
            <>
              <div className="chart-box">
                <ResponsiveContainer width="100%" height="100%">
                  <PieChart>
                    <Pie data={categoryData} dataKey="value" nameKey="name" innerRadius={55} outerRadius={90} paddingAngle={2}>
                      {categoryData.map((c, i) => <Cell key={c.name} fill={COLORS[i % COLORS.length]} />)}
                    </Pie>
                    <Tooltip formatter={(v) => money(v)} />
                  </PieChart>
                </ResponsiveContainer>
              </div>
              <ul className="legend">
                {categoryData.map((c, i) => (
                  <li key={c.name}>
                    <span className="dot" style={{ background: COLORS[i % COLORS.length] }} />
                    <span className="grow">{c.name}</span>
                    <span className="muted small">
                      {spent ? Math.round((c.value / spent) * 100) : 0}% of spending
                      {available > 0 ? ` · ${Math.round((c.value / available) * 100)}% of salary` : ''}
                    </span>
                    <strong>{money(c.value)}</strong>
                  </li>
                ))}
              </ul>
            </>
          )}
        </div>

        <div className="card">
          <h3>Spending by day</h3>
          <div className="chart-box">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={dailyData} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
                <CartesianGrid strokeDasharray="3 3" vertical={false} />
                <XAxis dataKey="day" tick={{ fontSize: 11 }} interval={2} />
                <YAxis tick={{ fontSize: 11 }} tickFormatter={compact} width={40} />
                <Tooltip formatter={(v) => money(v)} />
                <Bar dataKey="total" name="Spent" fill="#2f6fed" radius={[3, 3, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </div>
      </div>
    </div>
  );
}
