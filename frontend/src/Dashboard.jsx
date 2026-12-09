import { useEffect, useState } from 'react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Legend,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { api, currentMonth, money } from './api.js';
import { downloadCsv, fixed, percent } from './exportCsv.js';

const COLORS = ['#2f6fed', '#2e9e6b', '#d98a00', '#d64545', '#8a5cf6', '#14a3b8', '#e0559b', '#7a8599'];
const MONTH_LABELS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
const IN_COLOR = '#2e9e6b';
const OUT_COLOR = '#2f6fed';
const OUT_COLOR_LIGHT = '#a9c1f7';

// Days to divide by for the daily average: today's date for the running month, else the whole month.
function daysCounted(month) {
  const [y, m] = month.split('-').map(Number);
  const now = new Date();
  const thisMonth = y === now.getFullYear() && m === now.getMonth() + 1;
  if (thisMonth) return now.getDate();
  return new Date(y, m, 0).getDate();
}

const compact = (v) => (v >= 1000 ? `${Math.round(v / 100) / 10}k` : String(v));

export default function Dashboard() {
  const [month, setMonth] = useState(currentMonth());
  const [summary, setSummary] = useState(null);
  const [yearly, setYearly] = useState(null);
  const [error, setError] = useState('');
  const [account, setAccount] = useState(null);

  useEffect(() => {
    api('/summary/balance').then(setAccount).catch(() => setAccount(null));
  }, []);

  const year = month.slice(0, 4);

  useEffect(() => {
    api('/summary/monthly', { params: { month } })
      .then(setSummary)
      .catch((e) => setError(e.message));
  }, [month]);

  useEffect(() => {
    api('/summary/yearly', { params: { year } })
      .then(setYearly)
      .catch((e) => setError(e.message));
  }, [year]);

  if (error) return <p className="error">{error}</p>;
  if (!summary || !yearly) return <p className="muted">Loading…</p>;

  const outgoing = Number(summary.total);
  const incoming = Number(summary.incoming);
  const net = incoming - outgoing;
  const previousOutgoing = Number(summary.previousTotal);
  const previousIncoming = Number(summary.previousIncoming);
  const change = previousOutgoing > 0 ? ((outgoing - previousOutgoing) / previousOutgoing) * 100 : null;
  const dailyAverage = outgoing / daysCounted(month);
  const when = month === currentMonth() ? 'this month' : `in ${month}`;

  const categoryData = summary.byCategory.map((c) => ({ name: c.categoryName, value: Number(c.total) }));
  const dailyData = summary.daily.map((d) => ({ day: Number(d.date.slice(8)), total: Number(d.total) }));
  const yearlyData = yearly.months.map((m, i) => ({
    label: MONTH_LABELS[i],
    key: m.month,
    outgoing: Number(m.total),
    incoming: Number(m.incoming),
  }));

  const alerts = summary.budgets.filter((b) => b.status !== 'OK');
  const pickMonth = (d) => {
    const key = d?.payload?.key ?? d?.key;
    if (key) setMonth(key);
  };

  const exportCsv = () => {
    const rows = [
      ['Month', month],
      ['Incoming', fixed(incoming)],
      ['Outgoing', fixed(outgoing)],
      ['Net (incoming - outgoing)', fixed(net)],
      [],
      ['Category', 'Amount', '% of outgoing'],
    ];
    categoryData.forEach((c) => rows.push([c.name, fixed(c.value), percent(c.value, outgoing)]));
    rows.push(['Total outgoing', fixed(outgoing), '100.0']);
    downloadCsv(`budget-${month}.csv`, rows);
  };

  return (
    <div className="stack">
      <div className="row between wrap">
        <h2>Overview</h2>
        <div className="row">
          <button onClick={exportCsv}>Export to Excel</button>
          <input type="month" value={month} onChange={(e) => e.target.value && setMonth(e.target.value)} />
        </div>
      </div>

      {alerts.map((b) => (
        <div key={b.budgetId} className={b.status === 'EXCEEDED' ? 'alert danger' : 'alert warn'}>
          {b.status === 'EXCEEDED'
            ? `Over budget on ${b.categoryName}: ${money(b.spent)} of ${money(b.monthlyLimit)}`
            : `${b.categoryName} is at ${b.percentUsed}% of its budget (${money(b.spent)} of ${money(b.monthlyLimit)})`}
        </div>
      ))}

      <div className="kpis">
        <div className="card">
          <p className="muted small">Incoming {when}</p>
          <p className="big in">{money(incoming)}</p>
          <p className="muted small">Previous month {money(previousIncoming)}</p>
        </div>
        <div className="card">
          <p className="muted small">Outgoing {when}</p>
          <p className="big">{money(outgoing)}</p>
          <p className="muted small">
            {change === null
              ? `Previous month ${money(previousOutgoing)}`
              : <>
                  <span className={change > 0 ? 'up' : 'down'}>{change > 0 ? '▲' : '▼'} {Math.abs(change).toFixed(0)}%</span>
                  {' '}vs {money(previousOutgoing)} last month
                </>}
          </p>
        </div>
        <div className="card">
          <p className="muted small">Net {when} (incoming − outgoing)</p>
          <p className={net >= 0 ? 'big in' : 'big up'}>{net >= 0 ? '' : '−'}{money(Math.abs(net))}</p>
        </div>
        {account && account.balance != null && (
          <div className="card">
            <p className="muted small">Account balance</p>
            <p className="big">{money(account.balance)}</p>
            <p className="muted small">as of {account.asOf}</p>
            {account.estimated && (
              <p className="muted small">statement balance + entries added after it</p>
            )}
          </div>
        )}
        <div className="card">
          <p className="muted small">Daily average outgoing</p>
          <p className="big">{money(dailyAverage)}</p>
        </div>
        <div className="card">
          <p className="muted small">Transactions</p>
          <p className="big">{summary.count}</p>
        </div>
      </div>

      <div className="charts">
        <div className="card">
          <h3>Outgoing by category</h3>
          {categoryData.length === 0 ? (
            <p className="muted">Nothing went out this month.</p>
          ) : (
            <>
              <div className="chart-box">
                <ResponsiveContainer width="100%" height="100%">
                  <PieChart>
                    <Pie data={categoryData} dataKey="value" nameKey="name" innerRadius={55} outerRadius={90}
                         paddingAngle={2}>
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
                    <span className="muted small">{outgoing ? Math.round((c.value / outgoing) * 100) : 0}%</span>
                    <strong>{money(c.value)}</strong>
                  </li>
                ))}
              </ul>
            </>
          )}
        </div>

        <div className="card">
          <h3>Daily outgoing</h3>
          <div className="chart-box">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={dailyData} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
                <CartesianGrid strokeDasharray="3 3" vertical={false} />
                <XAxis dataKey="day" tick={{ fontSize: 11 }} interval={2} />
                <YAxis tick={{ fontSize: 11 }} tickFormatter={compact} width={40} />
                <Tooltip formatter={(v) => money(v)}
                         labelFormatter={(d) => `${month}-${String(d).padStart(2, '0')}`} />
                <Bar dataKey="total" name="Outgoing" fill={OUT_COLOR} radius={[3, 3, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </div>
      </div>

      <div className="card">
        <div className="row between wrap">
          <h3>{year} incoming vs outgoing</h3>
          <span className="muted small">
            In {money(yearly.incomingTotal)} · Out {money(yearly.total)} · click a month to open it
          </span>
        </div>
        <div className="chart-box">
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={yearlyData} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
              <CartesianGrid strokeDasharray="3 3" vertical={false} />
              <XAxis dataKey="label" tick={{ fontSize: 12 }} />
              <YAxis tick={{ fontSize: 11 }} tickFormatter={compact} width={40} />
              <Tooltip formatter={(v) => money(v)} />
              <Legend />
              <Bar dataKey="incoming" name="Incoming" fill={IN_COLOR} radius={[3, 3, 0, 0]} cursor="pointer"
                   onClick={pickMonth} />
              <Bar dataKey="outgoing" name="Outgoing" fill={OUT_COLOR} radius={[3, 3, 0, 0]} cursor="pointer"
                   onClick={pickMonth}>
                {yearlyData.map((m) => (
                  <Cell key={m.key} fill={m.key === month ? OUT_COLOR : OUT_COLOR_LIGHT} />
                ))}
              </Bar>
            </BarChart>
          </ResponsiveContainer>
        </div>
      </div>
    </div>
  );
}
