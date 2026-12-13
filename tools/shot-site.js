/* Screenshot the landing page and report what the browser found.
   Run: node tools/shot-site.js [outdir] */

const { chromium } = require("playwright");
const path = require("path");
const fs = require("fs");

const OUT = process.argv[2] || path.join(__dirname, "..", "site", ".shots");
const URL = "http://127.0.0.1:8811/index.html";

(async () => {
  fs.mkdirSync(OUT, { recursive: true });
  const browser = await chromium.launch();
  const problems = [];

  const sizes = [
    { name: "desktop", width: 1440, height: 900 },
    { name: "tablet", width: 768, height: 1024 },
    { name: "phone", width: 390, height: 844 },
  ];

  for (const size of sizes) {
    const page = await browser.newPage({ viewport: { width: size.width, height: size.height } });
    page.on("console", (m) => {
      if (m.type() === "error") problems.push(`${size.name} console: ${m.text()}`);
    });
    page.on("pageerror", (e) => problems.push(`${size.name} pageerror: ${e.message}`));
    page.on("requestfailed", (r) => problems.push(`${size.name} failed: ${r.url()}`));

    await page.goto(URL, { waitUntil: "networkidle" });
    await page.waitForTimeout(400);
    await page.screenshot({ path: path.join(OUT, `${size.name}-top.png`) });
    await page.screenshot({ path: path.join(OUT, `${size.name}-full.png`), fullPage: true });

    // the tool count on the page
    const tools = await page.$$eval(".tool", (nodes) => nodes.length);
    const chips = await page.$$eval(".chip", (nodes) => nodes.length);
    console.log(`${size.name}: tools=${tools} chips=${chips}`);
    await page.close();
  }

  // English and Indonesian, side by side
  for (const lang of ["en", "id"]) {
    const page = await browser.newPage({ viewport: { width: 1440, height: 900 } });
    await page.goto(URL, { waitUntil: "networkidle" });
    await page.click(`.lang button[data-lang="${lang}"]`);
    await page.waitForTimeout(300);
    await page.screenshot({ path: path.join(OUT, `lang-${lang}.png`) });
    const headline = await page.textContent("h1");
    const first = await page.textContent(".tool b");
    console.log(`${lang}: "${headline.trim()}" / first tool "${first}"`);
    await page.close();
  }

  // the filter and the search
  const page = await browser.newPage({ viewport: { width: 1440, height: 900 } });
  await page.goto(URL, { waitUntil: "networkidle" });
  await page.click('.chip[data-section="2"]');
  await page.waitForTimeout(200);
  console.log("after filter:", await page.$$eval(".tool", (n) => n.length));
  await page.fill("#q", "merge");
  await page.waitForTimeout(200);
  console.log("after search:", await page.$$eval(".tool", (n) => n.length));
  await page.screenshot({ path: path.join(OUT, "filter.png") });
  await page.close();

  await browser.close();
  if (problems.length) {
    console.log("PROBLEMS:");
    problems.forEach((p) => console.log("  " + p));
    process.exitCode = 1;
  } else {
    console.log("no console errors, no failed requests");
  }
})();
