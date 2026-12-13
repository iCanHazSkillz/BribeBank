/** The signed-in user as the app sees them, preferences included. */
export const PUBLIC_USER_SELECT = {
  id: true,
  familyId: true,
  username: true,
  displayName: true,
  role: true,
  avatarColor: true,
  avatarUrl: true,
  cardStyle: true,
  ticketBalance: true,
  createdAt: true,
  theme: true,
  celebrations: true,
  goalStoreItemId: true,
} as const;
