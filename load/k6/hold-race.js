import http from "k6/http";
import { check, sleep } from "k6";
import { Counter } from "k6/metrics";

const holdsCreated = new Counter("slotqueue_k6_holds_created");
const holdsConflicted = new Counter("slotqueue_k6_holds_conflicted");
const holdsConfirmed = new Counter("slotqueue_k6_holds_confirmed");

export const options = {
  vus: 100,
  duration: "30s",
  thresholds: {
    slotqueue_k6_holds_created: ["count>0"],
    slotqueue_k6_holds_conflicted: ["count>0"],
    slotqueue_k6_holds_confirmed: ["count==1"],
  },
};

const baseUrl = __ENV.API_BASE_URL || "http://127.0.0.1:8080";
const slug = __ENV.SLOTQUEUE_SLUG || "club-norte";
const slotId = __ENV.SLOT_ID;

let heldToken = null;
export default function () {
  if (!slotId) {
    throw new Error("SLOT_ID is required");
  }

  const vuId = __VU;
  const iteration = __ITER;
  const headers = {
    "Content-Type": "application/json",
    "Idempotency-Key": `k6-${vuId}-${iteration}`,
  };
  const response = http.post(
    `${baseUrl}/public/${slug}/holds`,
    JSON.stringify({ slotId, email: `k6-${vuId}-${iteration}@test.local` }),
    { headers }
  );

  if (response.status === 201) {
    holdsCreated.add(1);
    try {
      const body = response.json();
      heldToken = heldToken || body.holdToken;
      const confirmResponse = http.post(
        `${baseUrl}/public/${slug}/holds/${body.holdToken}/confirm`,
        null,
        {
          headers: {
            "Content-Type": "application/json",
            "Idempotency-Key": `k6-confirm-${vuId}-${iteration}`,
          },
        }
      );
      if (confirmResponse.status === 200) holdsConfirmed.add(1);
    } catch (_) {}
  } else if (response.status === 409) {
    holdsConflicted.add(1);
  }

  check(response, {
    "hold is 201 or 409": (r) => r.status === 201 || r.status === 409,
  });
  sleep(0.05);
}

export function handleSummary(data) {
  const metricCount = (name) => data.metrics[name]?.values?.count ?? 0;
  return {
    "load/k6/summary.json": JSON.stringify({
      created201: metricCount("slotqueue_k6_holds_created"),
      conflicts409: metricCount("slotqueue_k6_holds_conflicted"),
      confirmed200: metricCount("slotqueue_k6_holds_confirmed"),
    }, null, 2),
  };
}
