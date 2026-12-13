/* Check the tool icons: are they loading, and what do they look like?
   Run: node tools/check-icons.js */

const { chromium } = require("playwright");

(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 1440, height: 900 } });
  await page.goto("http://127.0.0.1:8811/index.html", { waitUntil: "networkidle" });
  const info = await page.evaluate(() => {
    const imgs = [...document.querySelectorAll(".tool .ico img")];
    return imgs.slice(0, 5).map((i) => ({
      src: i.getAttribute("src"),
      natural: i.naturalWidth + "x" + i.naturalHeight,
      complete: i.complete,
      box: Math.round(i.getBoundingClientRect().width) + "x" + Math.round(i.getBoundingClientRect().height),
      currentColor: getComputedStyle(i).color,
    }));
  });
  console.log(JSON.stringify(info, null, 1));

  const direct = await page.goto("http://127.0.0.1:8811/assets/icons/merge.svg", { waitUntil: "networkidle" });
  console.log("direct status", direct.status(), direct.headers()["content-type"]);
  await browser.close();
})();
