// Only hides what would fail; the server decides who may cancel (A5)
export const isAdmin = (me) => me?.role === 'ADMIN';

export const needsAdmin = (hash) => hash === '#all-bookings' || hash === '#users';

export function allowedPage(hash, me) {
  if (needsAdmin(hash) && isAdmin(me)) return hash;
  return ['#rooms', '#my-bookings', '#calendar', '#profile'].includes(hash) ? hash : '#';
}

// "me" is empty until the profile is loaded
export const isMine = (booking, me) => Boolean(me) && booking.bookedBy.id === me.id;

// The owner should know why an admin cancelled (A25)
export const needsReason = (booking, me) => !isMine(booking, me);

export const isActive = ({ status }) => status === 'APPROVED' || status === 'PENDING';

// Only before the start; after that, the server refuses (A19)
export const canEdit = (booking, now) => isActive(booking) && now < Date.parse(booking.startAt);
