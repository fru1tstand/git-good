export function formatLocalIsoDate(date = new Date()) {
  const year = String(date.getFullYear()).padStart(4, '0');
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

export function daysInMonth(year, month) {
  return new Date(Date.UTC(year, month, 0)).getUTCDate();
}

export function parseIsoDate(iso) {
  if (typeof iso !== 'string') return null;
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(iso.trim());
  if (!match) return null;
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  if (month < 1 || month > 12 || day < 1) return null;
  if (day > daysInMonth(year, month)) return null;
  return { year, month, day };
}

export function shiftIsoDate(iso, { months = 0, days = 0 } = {}) {
  let parsed = parseIsoDate(iso);
  if (!parsed) {
    parsed = parseIsoDate(formatLocalIsoDate());
  }
  let { year, month, day } = parsed;

  const deltaMonths = Number(months) || 0;
  if (deltaMonths !== 0) {
    const totalMonths = year * 12 + (month - 1) + deltaMonths;
    year = Math.floor(totalMonths / 12);
    month = ((totalMonths % 12) + 12) % 12 + 1;
    day = Math.min(day, daysInMonth(year, month));
  }

  const deltaDays = Number(days) || 0;
  if (deltaDays !== 0) {
    const shifted = new Date(Date.UTC(year, month - 1, day + deltaDays));
    year = shifted.getUTCFullYear();
    month = shifted.getUTCMonth() + 1;
    day = shifted.getUTCDate();
  }

  return `${String(year).padStart(4, '0')}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`;
}
