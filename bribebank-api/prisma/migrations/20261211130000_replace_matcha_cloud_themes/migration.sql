-- M14: Matcha and Cloud are replaced by Deep Sea (dark) and Lemonade (light).
-- Postgres can't drop enum values, so the type is recreated and existing picks move over.
ALTER TYPE "AppTheme" RENAME TO "AppTheme_old";
CREATE TYPE "AppTheme" AS ENUM ('MIDNIGHT', 'SORBET', 'DEEP_SEA', 'LEMONADE');
ALTER TABLE "User" ALTER COLUMN "theme" TYPE "AppTheme" USING (
  CASE "theme"::text
    WHEN 'MATCHA' THEN 'DEEP_SEA'
    WHEN 'CLOUD' THEN 'LEMONADE'
    ELSE "theme"::text
  END
)::"AppTheme";
DROP TYPE "AppTheme_old";
