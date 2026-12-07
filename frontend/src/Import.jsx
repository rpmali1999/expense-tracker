import { useState } from 'react';
import { api } from './api.js';

const TEMPLATE = [
  'date,amount,category,description',
  '2026-12-01,250.00,Food,Lunch',
  '05/12/2026,"1,200",Transport,Fuel',
  '2026-12-06,899,Shopping,"Shoes, school"',
].join('\n');

function downloadTemplate() {
  const url = URL.createObjectURL(new Blob([TEMPLATE + '\n'], { type: 'text/csv' }));
  const link = document.createElement('a');
  link.href = url;
  link.download = 'expenses-template.csv';
  link.click();
  URL.revokeObjectURL(url);
}

export default function Import() {
  const [file, setFile] = useState(null);
  const [password, setPassword] = useState('');
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const isPdf = file && file.name.toLowerCase().endsWith('.pdf');

  const upload = async (e) => {
    e.preventDefault();
    if (!file) return;
    setError('');
    setResult(null);
    setBusy(true);
    try {
      const form = new FormData();
      form.append('file', file);
      if (isPdf && password) form.append('password', password);
      setResult(await api('/import/expenses', { method: 'POST', body: form }));
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="stack">
      <form className="card stack" onSubmit={upload}>
        <h2>Import expenses</h2>
        <p className="muted small">
          Upload a <strong>CSV</strong>, <strong>Excel</strong> (.xls, .xlsx) or <strong>PDF</strong> file, such as a
          bank statement. Lines above the table and the summary at the bottom are ignored. Money going out
          (withdrawals) is saved as outgoing and money coming in (deposits, salary, interest) is saved as incoming.
          Rows you already have (same date, amount, category and description) are skipped, so importing the same
          file twice is safe. Outgoing rows without a category go to "Other" and incoming rows go to "Income".
        </p>
        <p className="muted small">
          Spreadsheets need a header row with a <strong>date</strong> column and an <strong>amount</strong> (or
          "Withdrawal Amt.") column; <strong>category</strong> and <strong>description</strong> are optional. Dates can
          be 2026-12-31, 31/12/2026 or 31/12/26 (day first), or like 31 Dec 2026. PDFs work best when each
          transaction is on one line and shows a running balance; scanned (picture) PDFs can't be read.
        </p>
        <div className="row wrap">
          <input type="file" accept=".csv,.xls,.xlsx,.pdf,text/csv,application/pdf"
                 onChange={(e) => setFile(e.target.files[0] || null)} />
          <button className="primary" disabled={!file || busy}>{busy ? 'Importing…' : 'Import'}</button>
          <button type="button" onClick={downloadTemplate}>Download CSV template</button>
        </div>
        {isPdf && (
          <label>
            PDF password (only if the PDF is protected)
            <input type="password" value={password} autoComplete="off"
                   onChange={(e) => setPassword(e.target.value)} />
          </label>
        )}
        {error && <p className="error">{error}</p>}
      </form>

      {result && (
        <div className="card stack">
          <h3>Import finished</h3>
          <div className="kpis">
            <div><p className="big">{result.imported}</p><p className="muted small">outgoing imported</p></div>
            <div><p className="big up-ok">{result.incomeImported}</p><p className="muted small">incoming imported</p></div>
            <div><p className="big">{result.duplicatesSkipped}</p><p className="muted small">duplicates skipped</p></div>
            <div><p className={result.failed ? 'big down-bad' : 'big'}>{result.failed}</p><p className="muted small">rows with problems</p></div>
          </div>
          {result.categoriesCreated.length > 0 && (
            <p className="small">New categories created: {result.categoriesCreated.join(', ')}</p>
          )}
          {result.errors.length > 0 && (
            <div>
              <p className="small muted">
                {result.failed > result.errors.length
                  ? `Showing the first ${result.errors.length} of ${result.failed} problems. `
                  : ''}
                Fix these rows in your file and import again; rows that worked won't be duplicated.
              </p>
              <ul className="errors">
                {result.errors.map((m) => <li key={m}>{m}</li>)}
              </ul>
            </div>
          )}
          <p className="small muted">
            Tip: for PDFs, check a few rows in the Expenses tab. Whether a row is incoming or outgoing is worked out
            from the running balance.
          </p>
        </div>
      )}
    </div>
  );
}
