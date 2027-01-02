const QUICK_LENGTHS = [15, 30, 60, 120];

// The length buttons in the booking form and the room search; the server's rules decide which ones exist (A62)
export const quickLengths = ({ stepMinutes, maxMinutes }, minutesLeft) => QUICK_LENGTHS
  .filter((minutes) => minutes % stepMinutes === 0 && minutes <= maxMinutes)
  .map((minutes) => ({ minutes, fits: minutes <= minutesLeft }));

// The lengths without a button, for "Other" in the room search (A73)
export function otherLengths({ stepMinutes, maxMinutes }) {
  const all = Array.from({ length: Math.floor(maxMinutes / stepMinutes) }, (_, index) => (index + 1) * stepMinutes);
  return all.filter((minutes) => !QUICK_LENGTHS.includes(minutes));
}
