/* Look at one section of the landing page, close up.
   Run: node tools/look-site.js [selector] [out.png] [width] */

const { chromium } = require("playwright");
const path = require("path");
const fs = require("fs");

const selector = process.argv[2] || ".shots";
const out = process.argv[3] || "section.png";
const width = parseInt(process.argv[4] || "1440", 10);
const OUT = path.join(__dirname, "..", "site", ".shots");

(async () => {
  fs.mkdirSync(OUT, { recursive: true });
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width, height: 900 } });
  await page.goto("http://127.0.0.1:8811/index.html", { waitUntil: "networkidle" });
  const box = await page.locator(selector).first().boundingBox();
  if (!box) {
    console.log("nothing matched", selector);
  } else {
    console.log(JSON.stringify(box));
    await page.locator(selector).first().screenshot({ path: path.join(OUT, out) });
  }
  await browser.close();
})();
