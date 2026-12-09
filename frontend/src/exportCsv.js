// Builds a CSV file in the browser and downloads it. Excel opens it directly (the BOM keeps ₹ and accents intact).
function cell(value) {
  const text = value == null ? '' : String(value);
  return /[",\n\r]/.test(text) ? `"${text.replace(/"/g, '""')}"` : text;
}

export function downloadCsv(filename, rows) {
  const body = rows.map((row) => row.map(cell).join(',')).join('\r\n');
  const blob = new Blob(['﻿' + body], { type: 'text/csv;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(url);
}

export const fixed = (n) => Number(n).toFixed(2);
export const percent = (part, whole) => (whole > 0 ? ((Number(part) / Number(whole)) * 100).toFixed(1) : '0.0');
