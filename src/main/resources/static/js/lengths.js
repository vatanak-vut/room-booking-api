const QUICK_LENGTHS = [15, 30, 60, 120];

// The length buttons in the booking form; the server's rules decide which ones exist (A62)
export const quickLengths = ({ stepMinutes, maxMinutes }, minutesLeft) => QUICK_LENGTHS
  .filter((minutes) => minutes % stepMinutes === 0 && minutes <= maxMinutes)
  .map((minutes) => ({ minutes, fits: minutes <= minutesLeft }));
