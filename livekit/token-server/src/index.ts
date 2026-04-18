import "dotenv/config";

import axios from "axios";
import express from "express";
import rateLimit from "express-rate-limit";
import { AccessToken, RoomServiceClient } from "livekit-server-sdk";

type LivekitRole = "publisher" | "subscriber";

type FamiliesResponse = {
  data?: Array<{ id?: number | string }>;
};

type MeResponse = {
  data?: {
    id?: number | string;
    fullName?: string;
  };
};

const requiredEnv = [
  "LIVEKIT_API_KEY",
  "LIVEKIT_API_SECRET",
  "LIVEKIT_URL",
  "NIMONS_API_BASE",
];

for (const name of requiredEnv) {
  if (!process.env[name]) {
    throw new Error(`Missing required environment variable: ${name}`);
  }
}

const LIVEKIT_API_KEY = process.env.LIVEKIT_API_KEY as string;
const LIVEKIT_API_SECRET = process.env.LIVEKIT_API_SECRET as string;
const LIVEKIT_URL = process.env.LIVEKIT_URL as string;
const NIMONS_API_BASE = process.env.NIMONS_API_BASE as string;
const LIVEKIT_TOKEN_TTL_SECONDS = Number(
  process.env.LIVEKIT_TOKEN_TTL_SECONDS ?? "3600",
);
const PORT = Number(process.env.PORT ?? "4000");

const nimonsApi = axios.create({
  baseURL: NIMONS_API_BASE,
  timeout: 10_000,
});

const livekitApiBase = LIVEKIT_URL
  .replace(/^wss:\/\//i, "https://")
  .replace(/^ws:\/\//i, "http://");

const roomService = new RoomServiceClient(
  livekitApiBase,
  LIVEKIT_API_KEY,
  LIVEKIT_API_SECRET,
);

async function hasActivePublisher(roomName: string): Promise<boolean> {
  const participants = await roomService.listParticipants(roomName);

  return participants.some((participant: any) => {
    if (!Array.isArray(participant?.tracks)) {
      return false;
    }

    return participant.tracks.some((track: any) => {
      const typeValue = track?.type;
      const sourceValue = track?.source;
      const typeText = String(typeValue ?? "").toLowerCase();
      const sourceText = String(sourceValue ?? "").toLowerCase();
      const muted = Boolean(track?.muted);

      const isVideoTrack = typeText.includes("video") || Number(typeValue) === 1;
      const isCameraSource =
        sourceText.includes("camera") ||
        sourceText.includes("source_camera") ||
        sourceText.includes("1") ||
        sourceText.includes("2");

      return isVideoTrack && isCameraSource && !muted;
    });
  });
}

const app = express();
app.use(express.json({ limit: "32kb" }));
app.use(
  rateLimit({
    windowMs: 60_000,
    max: 60,
    standardHeaders: true,
    legacyHeaders: false,
  }),
);

app.get("/health", (_req, res) => {
  res.json({ ok: true });
});

app.post("/livekit/token", async (req, res) => {
  const authorization = req.header("authorization");
  if (!authorization || !authorization.startsWith("Bearer ")) {
    return res.status(401).json({ error: "Missing or invalid Authorization header" });
  }

  const familyId = Number(req.body?.familyId);
  const role = req.body?.role as LivekitRole;

  if (!Number.isInteger(familyId) || familyId <= 0) {
    return res.status(400).json({ error: "familyId must be a positive integer" });
  }

  if (role !== "publisher" && role !== "subscriber") {
    return res.status(400).json({ error: "role must be either publisher or subscriber" });
  }

  try {
    const [meRes, familiesRes] = await Promise.all([
      nimonsApi.get<MeResponse>("/api/me", {
        headers: { Authorization: authorization },
      }),
      nimonsApi.get<FamiliesResponse>("/api/me/families", {
        headers: { Authorization: authorization },
      }),
    ]);

    const me = meRes.data?.data;
    const meId = Number(me?.id);

    if (!Number.isInteger(meId) || meId <= 0) {
      return res.status(502).json({ error: "Unexpected /api/me response" });
    }

    const families = Array.isArray(familiesRes.data?.data)
      ? familiesRes.data.data
      : [];

    const isMember = families.some((family) => Number(family?.id) === familyId);
    if (!isMember) {
      return res.status(403).json({ error: "User is not a member of this family" });
    }

    const room = `family-${familyId}`;
    const identity = `user-${meId}`;

    if (role === "publisher") {
      try {
        const activePublisherExists = await hasActivePublisher(room);
        if (activePublisherExists) {
          return res.status(409).json({
            error: "Another member is already broadcasting in this family",
          });
        }
      } catch {
        return res.status(502).json({
          error: "Failed to verify existing broadcaster state",
        });
      }
    }

    const accessToken = new AccessToken(LIVEKIT_API_KEY, LIVEKIT_API_SECRET, {
      identity,
      name: me?.fullName || identity,
      ttl: LIVEKIT_TOKEN_TTL_SECONDS,
    });

    accessToken.addGrant({
      room,
      roomJoin: true,
      canPublish: role === "publisher",
      canSubscribe: true,
      canPublishData: true,
    });

    const token = await accessToken.toJwt();

    return res.status(200).json({
      url: LIVEKIT_URL,
      token,
      room,
      identity,
      expiresAt: new Date(
        Date.now() + LIVEKIT_TOKEN_TTL_SECONDS * 1000,
      ).toISOString(),
    });
  } catch (error) {
    if (axios.isAxiosError(error)) {
      const upstreamStatus = error.response?.status;
      if (upstreamStatus === 401) {
        return res.status(401).json({ error: "Nimons360 token is invalid or expired" });
      }
      return res
        .status(upstreamStatus ?? 502)
        .json({ error: "Failed to verify user against Nimons360 backend" });
    }

    return res.status(500).json({ error: "Unexpected server error" });
  }
});

app.listen(PORT, () => {
  // eslint-disable-next-line no-console
  console.log(`Token server listening on :${PORT}`);
});
