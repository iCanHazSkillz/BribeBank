-- The invite a server's owner shares so new families can start on their server.
CREATE TABLE "ServerInvite" (
    "id" TEXT NOT NULL,
    "code" TEXT NOT NULL,
    "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "expiresAt" TIMESTAMP(3) NOT NULL,
    "uses" INTEGER NOT NULL DEFAULT 0,

    CONSTRAINT "ServerInvite_pkey" PRIMARY KEY ("id")
);

CREATE UNIQUE INDEX "ServerInvite_code_key" ON "ServerInvite"("code");
