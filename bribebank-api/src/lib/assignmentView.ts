import type { Prisma } from "@prisma/client";
import { prisma } from "./prisma.js";

/** What every assignment listing includes, so all endpoints return the same shape. */
export const ASSIGNMENT_INCLUDE = {
  bounty: true,
  recurrenceSeries: {
    select: {
      id: true,
      pausedAt: true,
      autoResumeSkipAt: true,
      currentStreak: true,
      active: true,
      nextOccurrenceAt: true,
      currentAssignmentId: true,
    },
  },
  user: {
    select: {
      id: true,
      displayName: true,
      role: true,
    },
  },
} satisfies Prisma.BountyAssignmentInclude;

export type AssignmentWithIncludes = Prisma.BountyAssignmentGetPayload<{ include: typeof ASSIGNMENT_INCLUDE }>;

/**
 * Adds the derived fields clients use (assigner name, series and streak state). Assigner names
 * are looked up in one query for the whole list.
 */
export async function enrichAssignments(assignments: AssignmentWithIncludes[]) {
  const assignerIds = [...new Set(assignments.map((a) => a.assignedBy))];
  const assigners = assignerIds.length
    ? await prisma.user.findMany({ where: { id: { in: assignerIds } }, select: { id: true, displayName: true } })
    : [];
  const names = new Map(assigners.map((u) => [u.id, u.displayName]));

  return assignments.map((assignment) => ({
    ...assignment,
    assignerName: names.get(assignment.assignedBy) || "Parent",
    recurrenceSeriesId: assignment.recurrenceSeriesId,
    seriesActive: !!assignment.recurrenceSeries?.active,
    seriesPaused: !!assignment.recurrenceSeries?.pausedAt,
    seriesPausedAt: assignment.recurrenceSeries?.pausedAt ?? null,
    seriesAutoResumeSkipAt: assignment.recurrenceSeries?.autoResumeSkipAt ?? null,
    currentStreak: assignment.recurrenceSeries?.currentStreak ?? 0,
    streakEnabled: !!assignment.bounty?.streakEnabled,
    isRecurring: !!assignment.bounty?.recurrenceEnabled,
    nextOccurrenceAt: assignment.recurrenceSeries?.nextOccurrenceAt ?? null,
    isCurrentOccurrence:
      !!assignment.recurrenceSeries && assignment.recurrenceSeries.currentAssignmentId === assignment.id,
  }));
}
