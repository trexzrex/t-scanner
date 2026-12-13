/* Measure the landing page: overflow, overlaps, and the sizes that matter.
   Run: node tools/measure-site.js */

const { chromium } = require("playwright");
const URL = "http://127.0.0.1:8811/index.html";

(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 1440, height: 900 } });
  await page.goto(URL, { waitUntil: "networkidle" });

  const info = await page.evaluate(() => {
    const hero = document.querySelector(".hero");
    const phone = document.querySelector(".phone");
    const wrap = document.querySelector(".phone-wrap");
    const floats = [...document.querySelectorAll(".float-card")].map((f) => {
      const r = f.getBoundingClientRect();
      return { cls: f.className, left: Math.round(r.left), right: Math.round(r.right), top: Math.round(r.top), bottom: Math.round(r.bottom) };
    });
    const heroRect = hero.getBoundingClientRect();
    const phoneRect = phone.getBoundingClientRect();
    const wrapRect = wrap.getBoundingClientRect();
    const eyebrow = document.querySelector(".hero .eyebrow").getBoundingClientRect();
    return {
      hero: { top: Math.round(heroRect.top), bottom: Math.round(heroRect.bottom), h: Math.round(heroRect.height) },
      phone: { top: Math.round(phoneRect.top), bottom: Math.round(phoneRect.bottom), h: Math.round(phoneRect.height) },
      wrap: { top: Math.round(wrapRect.top), left: Math.round(wrapRect.left) },
      floats,
      eyebrow: { left: Math.round(eyebrow.left), top: Math.round(eyebrow.top), bottom: Math.round(eyebrow.bottom) },
      docWidth: document.documentElement.scrollWidth,
      winWidth: window.innerWidth,
    };
  });
  console.log(JSON.stringify(info, null, 1));

  // horizontal scroll on the small screens
  for (const w of [375, 390, 768, 1024, 1440]) {
    const p = await browser.newPage({ viewport: { width: w, height: 800 } });
    await p.goto(URL, { waitUntil: "networkidle" });
    const over = await p.evaluate(() => document.documentElement.scrollWidth - window.innerWidth);
    console.log(`width ${w}: horizontal overflow ${over}px`);
    await p.close();
  }

  await browser.close();
})();
