import { Link } from "react-router-dom";
import { CalendarDays, Flame, Puzzle } from "lucide-react";
import { Avatar } from "./UI";

export default function FriendCard({ person, children }) {
  const name = person.fullName || person.username || "User";
  const profile = "/u/" + encodeURIComponent(person.username);
  return <article className="panel friend-card">
    <Link className="friend-avatar" to={profile} aria-label={`View ${name}'s profile`}><Avatar user={{...person, fullName:name}} /></Link>
    <div className="friend-info">
      <h2><Link to={profile}>{name}</Link></h2><p className="friend-handle">@{person.username}</p>
      {(person.totalSolved != null || person.currentStreak != null || person.lastActive) && <div className="friend-stats">
        {person.totalSolved != null && <span><Puzzle size={15} aria-hidden="true" />{person.totalSolved} tracked problems</span>}
        {person.currentStreak != null && <span><Flame size={15} aria-hidden="true" />{person.currentStreak} {person.currentStreak === 1 ? "day" : "days"} streak</span>}
        {person.lastActive && <span><CalendarDays size={15} aria-hidden="true" />Last active: {person.lastActive}</span>}
      </div>}
    </div>
    {children && <div className="friend-actions">{children}</div>}
  </article>;
}
