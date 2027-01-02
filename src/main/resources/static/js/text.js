// plural(1, 'seat') -> "1 seat", plural(4, 'seat') -> "4 seats"
export const plural = (count, word) => `${count} ${word}${count === 1 ? '' : 's'}`;

// 30 -> "30 minutes", 90 -> "1 hour 30 minutes", 120 -> "2 hours"
export function durationText(minutes) {
  const hours = Math.floor(minutes / 60);
  const remainingMinutes = minutes % 60;
  if (hours > 0) {
    return `${hours} ${hours === 1 ? 'hour' : 'hours'}${remainingMinutes > 0 ? ` ${remainingMinutes} minutes` : ''}`;
  }
  return `${minutes} minutes`;
}

// For the narrow "For" list: 30 -> "30m", 90 -> "1h 30m"
export function shortDuration(minutes) {
  const hours = Math.floor(minutes / 60);
  return [hours && `${hours}h`, minutes % 60 && `${minutes % 60}m`].filter(Boolean).join(' ');
}

// For screen readers: every free time says which room it books (A68)
export function bookLabel(roomName, range, from) {
  if (from) {
    return `Book ${from} in ${roomName}, free ${range}`;
  }
  return `Book ${roomName}, ${range}`;
}

// "Dara Sok" -> "DS"; the first and last word, so a long name still gives 2 letters
export function initials(fullName) {
  const words = fullName.trim().split(/\s+/);
  const letters = words.length > 1 ? [words[0], words.at(-1)] : words;
  return letters.map((word) => [...word][0] ?? '').join('').toUpperCase();
}

// "MEMBER" -> "Member"
export const roleText = (role) => role[0] + role.slice(1).toLowerCase();

// "Dara", or "Dara, for Marketing"
export const bookerText = ({ bookedBy, bookedFor }) => (bookedFor ? `${bookedBy.fullName}, for ${bookedFor}` : bookedBy.fullName);
