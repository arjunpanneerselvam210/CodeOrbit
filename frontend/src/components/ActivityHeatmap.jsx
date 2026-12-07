import {useEffect, useId, useMemo, useState} from 'react';
import {createPortal} from 'react-dom';
import {calendarMonths} from './calendar';

// Each month has its own calendar columns, including empty weekday offsets.
export default function ActivityHeatmap({year, month = 0, activity = []}) {
  const months = useMemo(() => calendarMonths(year, month), [year, month]);
  const byDate = useMemo(() => new Map(activity.map(day => [day.date, day])), [activity]);
  const [tooltip, setTooltip] = useState(null);
  const tooltipId = useId();
  useEffect(() => {
    const dismiss = () => setTooltip(null);
    const onKey = event => { if (event.key === 'Escape') dismiss(); };
    window.addEventListener('scroll', dismiss, true);
    window.addEventListener('resize', dismiss);
    window.addEventListener('keydown', onKey);
    return () => { window.removeEventListener('scroll', dismiss, true); window.removeEventListener('resize', dismiss); window.removeEventListener('keydown', onKey); };
  }, []);
  function showTooltip(event, date, count, platforms) {
    const rect = event.currentTarget.getBoundingClientRect();
    const width = Math.min(260, window.innerWidth - 24);
    setTooltip({date, count, platforms, width, left: Math.max(12, Math.min(rect.left + rect.width / 2 - width / 2, window.innerWidth - width - 12)), top: rect.top, below: rect.top < 150, bottom: rect.bottom});
  }
  return <div className="heatmap-scroll"><div className="heatmap-calendar" aria-label={`Coding activity in ${year}`}>
    {months.map(item => <div className="heatmap-month" key={item.index}>
      <div className="heatmap-month-grid">{item.cells.map((date, index) => {
        if (!date) return <span className="heatmap-empty" key={`empty-${index}`} aria-hidden="true"/>;
        const entry = byDate.get(date), count = entry?.total || 0;
        const level = count === 0 ? 0 : count <= 2 ? 1 : count <= 5 ? 2 : count <= 9 ? 3 : 4;
        const platforms = Object.entries(entry?.perPlatform || {});
        const breakdown = platforms.map(([name, value]) => `${name}: ${value}`).join(', ');
        const label = `${date}: ${count} accepted submissions${breakdown ? ` · ${breakdown}` : ''}`;
        return <span key={date} className={`heatmap-day level-${level}`} tabIndex={0} aria-label={label}
          aria-describedby={tooltip?.date === date ? tooltipId : undefined}
          onMouseEnter={event => showTooltip(event, date, count, platforms)} onMouseLeave={() => setTooltip(null)}
          onFocus={event => showTooltip(event, date, count, platforms)} onBlur={() => setTooltip(null)} />;
      })}</div>
      <span className="heatmap-month-label">{item.name}</span>
    </div>)}
  </div>{tooltip && createPortal(<div id={tooltipId} role="tooltip" className={`heatmap-tooltip${tooltip.below ? ' heatmap-tooltip-below' : ''}`}
    style={{left: tooltip.left, width: tooltip.width, top: tooltip.below ? tooltip.bottom + 10 : tooltip.top - 10}}>
    <strong>{tooltip.date}</strong><span>{tooltip.count} accepted {tooltip.count === 1 ? 'submission' : 'submissions'}</span>
    {tooltip.platforms.length > 0 && <div className="heatmap-tooltip-platforms">{tooltip.platforms.map(([name,value]) => <span key={name}>{name}: {value}</span>)}</div>}
  </div>, document.body)}</div>;
}
