const difficultyColors = {
  EASY: '#39bd8b',
  MEDIUM: '#f6bd43',
  HARD: '#f06069',
  UNKNOWN: '#8b8da6',
};

export function difficultyColor(name, fallback) {
  return difficultyColors[String(name).toUpperCase()] || fallback;
}
