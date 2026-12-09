-- CreateEnum
CREATE TYPE "UserRole" AS ENUM ('ADMIN', 'LAWYER', 'CLIENT');

-- CreateTable
CREATE TABLE "User" (
    "id" TEXT NOT NULL,
    "name" TEXT NOT NULL,
    "email" TEXT NOT NULL,
    "passwordHash" TEXT,
    "role" "UserRole" NOT NULL DEFAULT 'CLIENT',
    "active" BOOLEAN NOT NULL DEFAULT true,
    "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updatedAt" TIMESTAMP(3) NOT NULL,

    CONSTRAINT "User_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "Client" (
    "id" TEXT NOT NULL,
    "userId" TEXT NOT NULL,
    "cpf" TEXT,
    "phone" TEXT,
    "notes" TEXT,
    "active" BOOLEAN NOT NULL DEFAULT true,
    "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updatedAt" TIMESTAMP(3) NOT NULL,

    CONSTRAINT "Client_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "LegalProcess" (
    "id" TEXT NOT NULL,
    "clientId" TEXT NOT NULL,
    "numeroCnj" TEXT NOT NULL,
    "numeroLimpo" TEXT NOT NULL,
    "tribunal" TEXT NOT NULL,
    "tribunalEndpointAlias" TEXT NOT NULL,
    "title" TEXT,
    "internalStatus" TEXT,
    "clientSummary" TEXT,
    "area" TEXT,
    "courtName" TEXT,
    "judgingBody" TEXT,
    "processClass" TEXT,
    "filingDate" TIMESTAMP(3),
    "subjects" JSONB,
    "datajudRaw" JSONB,
    "lastDatajudSyncAt" TIMESTAMP(3),
    "visibleToClient" BOOLEAN NOT NULL DEFAULT true,
    "active" BOOLEAN NOT NULL DEFAULT true,
    "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updatedAt" TIMESTAMP(3) NOT NULL,

    CONSTRAINT "LegalProcess_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "ProcessMovement" (
    "id" TEXT NOT NULL,
    "processId" TEXT NOT NULL,
    "externalId" TEXT,
    "movementDate" TIMESTAMP(3),
    "originalDescription" TEXT NOT NULL,
    "simplifiedSummary" TEXT,
    "source" TEXT NOT NULL DEFAULT 'DATAJUD',
    "visibleToClient" BOOLEAN NOT NULL DEFAULT false,
    "approvedByLawyer" BOOLEAN NOT NULL DEFAULT false,
    "raw" JSONB,
    "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updatedAt" TIMESTAMP(3) NOT NULL,

    CONSTRAINT "ProcessMovement_pkey" PRIMARY KEY ("id")
);

-- CreateIndex
CREATE UNIQUE INDEX "User_email_key" ON "User"("email");

-- CreateIndex
CREATE UNIQUE INDEX "Client_userId_key" ON "Client"("userId");

-- CreateIndex
CREATE INDEX "LegalProcess_clientId_idx" ON "LegalProcess"("clientId");

-- CreateIndex
CREATE INDEX "LegalProcess_numeroLimpo_idx" ON "LegalProcess"("numeroLimpo");

-- CreateIndex
CREATE INDEX "LegalProcess_tribunal_idx" ON "LegalProcess"("tribunal");

-- CreateIndex
CREATE INDEX "ProcessMovement_processId_idx" ON "ProcessMovement"("processId");

-- CreateIndex
CREATE INDEX "ProcessMovement_movementDate_idx" ON "ProcessMovement"("movementDate");

-- AddForeignKey
ALTER TABLE "Client" ADD CONSTRAINT "Client_userId_fkey" FOREIGN KEY ("userId") REFERENCES "User"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "LegalProcess" ADD CONSTRAINT "LegalProcess_clientId_fkey" FOREIGN KEY ("clientId") REFERENCES "Client"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "ProcessMovement" ADD CONSTRAINT "ProcessMovement_processId_fkey" FOREIGN KEY ("processId") REFERENCES "LegalProcess"("id") ON DELETE CASCADE ON UPDATE CASCADE;
