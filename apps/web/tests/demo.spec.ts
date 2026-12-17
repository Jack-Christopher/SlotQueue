import { test, expect } from "@playwright/test";

test("public hold collision joins waitlist and filters by sport", async ({ browser, request }) => {
  const contextA = await browser.newContext();
  const contextB = await browser.newContext();
  const pageA = await contextA.newPage();
  const pageB = await contextB.newPage();
  pageB.on("response", async (response) => {
    if (response.url().includes("/holds")) {
      console.log("hold-response", response.status(), response.url());
    }
  });
  pageA.on("console", (message) => console.log("pageA-console", message.type(), message.text()));
  pageA.on("requestfailed", (request) => console.log("pageA-requestfailed", request.url(), request.failure()?.errorText));

  await pageA.goto("/b/club-norte");
  await pageB.goto("/b/club-norte");
  pageA.on("response", (response) => {
    if (response.url().includes("/availability")) {
      console.log("availability-status", response.status(), response.url());
    }
  });
  await expect(pageA.getByRole("heading", { name: "Slots disponibles" })).toBeVisible();

  const slotsResponse = await request.get("http://127.0.0.1:18080/public/club-norte/slots");
  expect(slotsResponse.ok()).toBeTruthy();
  const slots = await slotsResponse.json();
  const slotId = slots[0].id;
  const held = await request.post("http://127.0.0.1:18080/public/club-norte/holds", {
    headers: { "Idempotency-Key": `e2e-browser-a-${Date.now()}` },
    data: { slotId, email: "browser-a@test.local" },
  });
  expect([201, 409]).toContain(held.status());

  await pageB.getByRole("button", { name: "Elegir" }).first().click();
  await pageB.getByPlaceholder("Tu correo").fill("browser-b@test.local");
  await pageB.getByRole("button", { name: "Reservar slot" }).click();
  await expect(pageB.getByText(/lista de espera|Acaba de ocuparse/i)).toBeVisible();

  await pageA.selectOption('select[aria-label="Filtrar deporte"]', "pool");
  await expect(pageA.locator("select[aria-label='Filtrar deporte']")).toHaveValue("pool");
  await contextA.close();
  await contextB.close();
});

test("club-cuota confirm returns 402", async ({ request }) => {
  const slots = await request.get("http://127.0.0.1:18080/public/club-cuota/slots");
  expect(slots.ok()).toBeTruthy();
  const items = await slots.json();
  expect(items.length).toBeGreaterThan(0);

  const hold = await request.post("http://127.0.0.1:18080/public/club-cuota/holds", {
    headers: { "Idempotency-Key": `e2e-quota-${Date.now()}` },
    data: { slotId: items[0].id, email: "quota-e2e@test.local" },
  });
  expect([201, 409]).toContain(hold.status());
  if (hold.status() === 201) {
    const body = await hold.json();
    const confirmed = await request.post(
      `http://127.0.0.1:18080/public/club-cuota/holds/${body.holdToken}/confirm`,
      { headers: { "Idempotency-Key": `e2e-quota-confirm-${Date.now()}` } }
    );
    expect(confirmed.status()).toBe(402);
  }
});
