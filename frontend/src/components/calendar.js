export function calendarMonths(year, month = 0) {
  if (!Number.isInteger(year) || year < 1970 || year > 9999) return [];
  return Array.from({length: 12}, (_, index) => {
    const first = new Date(Date.UTC(year, index, 1));
    const count = new Date(Date.UTC(year, index + 1, 0)).getUTCDate();
    const cells = Array((first.getUTCDay() + 6) % 7).fill(null);
    for (let day = 1; day <= count; day++) cells.push(new Date(Date.UTC(year, index, day)).toISOString().slice(0, 10));
    while (cells.length % 7) cells.push(null);
    return {index, name: first.toLocaleString('en', {month: 'short', timeZone: 'UTC'}), cells};
  }).filter(item => !month || item.index + 1 === month);
}
