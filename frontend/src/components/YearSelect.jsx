import {useEffect, useState} from 'react';

const FIRST_YEAR = 2026;
export default function YearSelect({value, onChange, label = 'Year'}) {
  const [currentYear, setCurrentYear] = useState(() => new Date().getFullYear());
  useEffect(() => {
    const timer = setInterval(() => setCurrentYear(new Date().getFullYear()), 60 * 60 * 1000);
    return () => clearInterval(timer);
  }, []);
  const first = Math.min(FIRST_YEAR, currentYear, value);
  const last = Math.max(currentYear, value);
  return <select aria-label={label} value={value} onChange={event => onChange(Number(event.target.value))}>
    {Array.from({length: last - first + 1}, (_, index) => last - index).map(year => <option key={year} value={year}>{year}</option>)}
  </select>;
}
