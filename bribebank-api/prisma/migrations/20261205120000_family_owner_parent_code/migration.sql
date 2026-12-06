-- Family owner and a join code for parents.
ALTER TABLE "Family" ADD COLUMN "parentJoinCode" TEXT;
ALTER TABLE "Family" ADD COLUMN "parentJoinCodeExpiry" TIMESTAMP(3);
ALTER TABLE "Family" ADD COLUMN "ownerId" TEXT;

CREATE UNIQUE INDEX "Family_parentJoinCode_key" ON "Family"("parentJoinCode");
CREATE UNIQUE INDEX "Family_ownerId_key" ON "Family"("ownerId");

-- Existing families: the oldest parent (the creator, unless they left) becomes the owner.
UPDATE "Family" f
SET "ownerId" = (
  SELECT u."id" FROM "User" u
  WHERE u."familyId" = f."id" AND u."role" = 'PARENT'
  ORDER BY u."createdAt" ASC, u."id" ASC
  LIMIT 1
);
