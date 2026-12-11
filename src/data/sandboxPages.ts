import { getIframeBridgeScript } from '../bridge/iframeBridgeScript';
import { AutomationScript } from '../types/browser';

export const DEFAULT_AUTOMATION_SCRIPTS: AutomationScript[] = [
  {
    id: 'preset-extract-links',
    name: 'Extract Links & Headings',
    description: 'Collects visible headings and links from the active page',
    isBuiltIn: true,
    code: `const headings = Array.from(document.querySelectorAll('h1, h2, h3'))
  .map(el => el.innerText.trim())
  .filter(Boolean);

const links = Array.from(document.querySelectorAll('a[href]'))
  .map(a => ({ text: a.innerText.trim().slice(0, 40), href: a.getAttribute('href') }))
  .slice(0, 12);

console.log('Automation extracted', headings.length, 'headings and', links.length, 'links');
return { headings, links };`,
  },
  {
    id: 'preset-autofill-form',
    name: 'Auto-Fill & Submit Test Form',
    description: 'Fills text, email, and search fields with realistic QA test data',
    isBuiltIn: true,
    code: `let filled = 0;
document.querySelectorAll('input, textarea').forEach((field) => {
  const type = (field.getAttribute('type') || 'text').toLowerCase();
  if (type === 'email') {
    field.value = 'qa.engineer@kitedev.app';
    filled++;
  } else if (type === 'password') {
    field.value = 'TestPass#2026';
    filled++;
  } else if (type === 'text' || type === 'search' || field.tagName === 'TEXTAREA') {
    field.value = 'Automated QA Test Input';
    filled++;
  }
  field.dispatchEvent(new Event('input', { bubbles: true }));
  field.dispatchEvent(new Event('change', { bubbles: true }));
});

console.info('Auto-filled', filled, 'form fields');
return 'Filled ' + filled + ' field(s)';`,
  },
  {
    id: 'preset-highlight-targets',
    name: 'Highlight Clickable Targets',
    description: 'Draws a crisp outline around every button, link, and input',
    isBuiltIn: true,
    code: `const targets = document.querySelectorAll('button, a, input, select');
targets.forEach((el) => {
  el.style.outline = '2px solid #3B82F6';
  el.style.outlineOffset = '2px';
});
return 'Highlighted ' + targets.length + ' interactive elements';`,
  },
  {
    id: 'preset-scrape-prices',
    name: 'Scrape Product Cards',
    description: 'Reads item names and prices from the Commerce QA Lab',
    isBuiltIn: true,
    code: `const items = Array.from(document.querySelectorAll('[data-product-card]')).map((card) => ({
  name: card.querySelector('[data-product-name]')?.textContent?.trim() || 'Unknown',
  price: card.querySelector('[data-product-price]')?.textContent?.trim() || 'N/A',
}));
if (items.length === 0) {
  return 'No [data-product-card] elements found. Open Commerce QA Lab to test.';
}
console.table ? console.log('Scraped products:', items) : console.log(items);
return items;`,
  },
];

export interface QuickBookmark {
  label: string;
  url: string;
  subtitle: string;
}

export const QUICK_BOOKMARKS: QuickBookmark[] = [
  { label: 'Start Page', url: 'kitedev://home', subtitle: 'Bookmarks & QA sandboxes' },
  { label: 'Commerce QA Lab', url: 'kitedev://store-qa', subtitle: 'Forms, cart & network testing' },
  { label: 'DOM & Storage Lab', url: 'kitedev://dom-lab', subtitle: 'Console, storage & API hooks' },
  { label: 'Example.com', url: 'https://example.com', subtitle: 'Live external web page' },
  { label: 'Hacker News', url: 'https://news.ycombinator.com', subtitle: 'Live web feed via proxy' },
];

export function isInternalPage(url: string): boolean {
  return url.startsWith('kitedev://');
}

export function buildInternalPageHtml(url: string, tabId: string): string {
  const bridge = getIframeBridgeScript(tabId, url);

  if (url === 'kitedev://store-qa') {
    return `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Commerce QA Lab — KiteDev</title>
  <style>
    * { box-sizing: border-box; }
    body { margin: 0; font-family: 'DM Sans', system-ui, sans-serif; background: #0f172a; color: #f1f5f9; padding: 24px; line-height: 1.5; }
    .wrap { max-width: 820px; margin: 0 auto; }
    h1 { font-size: 22px; margin: 0 0 6px; }
    p.sub { color: #94a3b8; font-size: 14px; margin: 0 0 20px; }
    .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 14px; margin-bottom: 24px; }
    .card { background: #1e293b; border: 1px solid #334155; border-radius: 10px; padding: 16px; }
    .card h3 { margin: 0 0 4px; font-size: 15px; }
    .price { color: #60a5fa; font-weight: 600; font-size: 14px; margin-bottom: 12px; }
    button { background: #2563eb; color: white; border: none; padding: 8px 14px; border-radius: 8px; cursor: pointer; font-size: 13px; font-weight: 500; }
    button:hover { background: #1d4ed8; }
    button.sec { background: #334155; }
    form { background: #1e293b; border: 1px solid #334155; border-radius: 10px; padding: 18px; display: grid; gap: 12px; }
    label { display: grid; gap: 6px; font-size: 13px; color: #cbd5e1; }
    input, textarea { width: 100%; background: #0f172a; border: 1px solid #334155; color: #f8fafc; border-radius: 8px; padding: 9px 12px; font-size: 14px; }
    .status { margin-top: 10px; font-size: 13px; color: #34d399; }
  </style>
</head>
<body>
  <div class="wrap">
    <h1>Commerce QA Lab</h1>
    <p class="sub">Interactive sandbox for testing DOM inspection, Network requests, Storage updates, and JS Automation scripts.</p>

    <div class="grid">
      <div class="card" data-product-card>
        <h3 data-product-name>Mechanical Keycap Set</h3>
        <div class="price" data-product-price>$64.00</div>
        <button type="button" onclick="addToCart('Mechanical Keycap Set', 64)">Add to Cart</button>
      </div>
      <div class="card" data-product-card>
        <h3 data-product-name>USB-C Logic Analyzer</h3>
        <div class="price" data-product-price>$129.00</div>
        <button type="button" onclick="addToCart('USB-C Logic Analyzer', 129)">Add to Cart</button>
      </div>
      <div class="card" data-product-card>
        <h3 data-product-name>Anodized Tablet Stand</h3>
        <div class="price" data-product-price>$48.00</div>
        <button type="button" onclick="addToCart('Anodized Tablet Stand', 48)">Add to Cart</button>
      </div>
    </div>

    <form id="checkout-form" onsubmit="submitOrder(event)">
      <strong>Quick Order Form (Try "Auto-Fill & Submit Test Form" in JS Automation)</strong>
      <label>Customer Name <input type="text" name="name" placeholder="Jane Doe" /></label>
      <label>Work Email <input type="email" name="email" placeholder="jane@company.com" /></label>
      <label>Delivery Notes <textarea name="notes" rows="2" placeholder="Leave at reception"></textarea></label>
      <div style="display:flex; gap:10px; align-items:center; flex-wrap:wrap;">
        <button type="submit">Place Test Order</button>
        <button type="button" class="sec" onclick="fetchCatalog()">Trigger API Fetch</button>
      </div>
      <div id="order-status" class="status"></div>
    </form>
  </div>

  <script>
    function addToCart(name, price) {
      try {
        var cart = JSON.parse(localStorage.getItem('qa_cart') || '[]');
        cart.push({ name: name, price: price, addedAt: new Date().toISOString() });
        localStorage.setItem('qa_cart', JSON.stringify(cart));
        document.cookie = 'last_item=' + encodeURIComponent(name) + '; path=/';
      } catch (_) {}
      console.log('Added to cart:', name, '$' + price);
      document.getElementById('order-status').textContent = 'Added "' + name + '" to cart.';
    }

    function submitOrder(e) {
      e.preventDefault();
      var fd = new FormData(e.target);
      var payload = Object.fromEntries(fd.entries());
      console.info('Order submitted:', payload);
      document.getElementById('order-status').textContent = 'Order recorded for ' + (payload.email || 'guest') + '.';
    }

    function fetchCatalog() {
      fetch('/api/android-files')
        .then(function(r) { return r.json(); })
        .then(function(d) {
          console.log('Fetched API response, files count:', (d.files || []).length);
          document.getElementById('order-status').textContent = 'Network request completed (200 OK).';
        })
        .catch(function(err) {
          console.error('Fetch failed:', err.message);
        });
    }
  </script>
  ${bridge}
</body>
</html>`;
  }

  if (url === 'kitedev://dom-lab') {
    return `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>DOM & Storage Lab — KiteDev</title>
  <style>
    * { box-sizing: border-box; }
    body { margin: 0; font-family: 'DM Sans', system-ui, sans-serif; background: #0f172a; color: #f1f5f9; padding: 24px; line-height: 1.5; }
    .wrap { max-width: 780px; margin: 0 auto; }
    h1 { font-size: 22px; margin: 0 0 6px; }
    p.sub { color: #94a3b8; font-size: 14px; margin: 0 0 20px; }
    .panel { background: #1e293b; border: 1px solid #334155; border-radius: 10px; padding: 18px; margin-bottom: 16px; }
    .actions { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 12px; }
    button { background: #2563eb; color: #fff; border: none; border-radius: 8px; padding: 9px 14px; font-size: 13px; cursor: pointer; font-weight: 500; }
    button.warn { background: #b45309; }
    button.err { background: #b91c1c; }
    button.sec { background: #334155; }
    ul { margin: 12px 0 0; padding-left: 18px; color: #cbd5e1; }
  </style>
</head>
<body>
  <div class="wrap">
    <h1>DOM, Console &amp; Storage Lab</h1>
    <p class="sub">Open DevTools on the right and click any control below to inspect live telemetry.</p>

    <div class="panel">
      <strong>Console Telemetry Triggers</strong>
      <div class="actions">
        <button onclick="console.log('Standard log event at', new Date().toLocaleTimeString())">Emit console.log</button>
        <button class="warn" onclick="console.warn('Deprecated selector usage detected')">Emit console.warn</button>
        <button class="err" onclick="console.error('Simulated validation exception: missing token')">Emit console.error</button>
      </div>
    </div>

    <div class="panel">
      <strong>Storage &amp; Dynamic DOM Mutations</strong>
      <div class="actions">
        <button class="sec" onclick="writeStorage()">Write localStorage + Cookie</button>
        <button class="sec" onclick="appendNode()">Append DOM Node</button>
        <button class="sec" onclick="triggerNetwork()">Fire JSON Request</button>
      </div>
      <ul id="dynamic-list">
        <li>Initial node #1 (inspect me in Elements)</li>
      </ul>
    </div>
  </div>
  <script>
    var nodeIdx = 2;
    function writeStorage() {
      try {
        localStorage.setItem('kitedev_session_mode', 'inspection');
        sessionStorage.setItem('last_action_ts', String(Date.now()));
        document.cookie = 'qa_theme=dark; path=/';
        console.info('Updated localStorage, sessionStorage, and cookie.');
      } catch (e) {
        console.warn('Storage unavailable in sandbox:', e.message);
      }
    }
    function appendNode() {
      var li = document.createElement('li');
      li.id = 'node-' + nodeIdx;
      li.textContent = 'Appended node #' + nodeIdx++;
      document.getElementById('dynamic-list').appendChild(li);
      console.log('Appended DOM node #' + (nodeIdx - 1));
    }
    function triggerNetwork() {
      fetch('/api/android-files').then(function(r) {
        console.log('Network status:', r.status);
      });
    }
  </script>
  ${bridge}
</body>
</html>`;
  }

  // Default: kitedev://home
  return `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>New Tab — KiteDev Browser</title>
  <style>
    * { box-sizing: border-box; }
    body { margin: 0; font-family: 'DM Sans', system-ui, sans-serif; background: #0b0f17; color: #f1f5f9; padding: 32px 20px; }
    .container { max-width: 760px; margin: 0 auto; }
    h1 { font-size: 26px; font-weight: 700; letter-spacing: -0.02em; margin: 0 0 8px; }
    .lead { color: #94a3b8; font-size: 14px; margin: 0 0 28px; max-width: 560px; line-height: 1.6; }
    .section-title { font-size: 12px; font-weight: 600; color: #94a3b8; margin: 0 0 12px; }
    .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(210px, 1fr)); gap: 12px; margin-bottom: 28px; }
    a.tile { display: block; text-decoration: none; background: #131a26; border: 1px solid #1e293b; border-radius: 12px; padding: 16px; transition: border-color 150ms ease; }
    a.tile:hover { border-color: #3b82f6; }
    .tile-name { color: #f8fafc; font-weight: 600; font-size: 14px; margin-bottom: 4px; }
    .tile-desc { color: #94a3b8; font-size: 12px; }
    .tips { border-top: 1px solid #1e293b; padding-top: 20px; display: grid; gap: 8px; font-size: 13px; color: #94a3b8; }
    .tips strong { color: #e2e8f0; }
  </style>
</head>
<body>
  <div class="container">
    <h1>KiteDev Browser</h1>
    <p class="lead">Enter any URL or search query in the address bar above. Open the sticky DevTools panel on the right to inspect Console, Elements, Network, and Storage, or open JS Automation to run custom scripts.</p>

    <div class="section-title">Quick Launch &amp; QA Sandboxes</div>
    <div class="grid">
      <a class="tile" href="kitedev://store-qa">
        <div class="tile-name">Commerce QA Lab</div>
        <div class="tile-desc">Product cards, form autofill, cart storage &amp; API test</div>
      </a>
      <a class="tile" href="kitedev://dom-lab">
        <div class="tile-name">DOM &amp; Storage Lab</div>
        <div class="tile-desc">Live console logs, DOM mutations &amp; cookie inspection</div>
      </a>
      <a class="tile" href="https://example.com">
        <div class="tile-name">Example.com</div>
        <div class="tile-desc">External live HTML page loaded via safe proxy</div>
      </a>
      <a class="tile" href="https://news.ycombinator.com">
        <div class="tile-name">Hacker News</div>
        <div class="tile-desc">Test link extraction &amp; DOM inspection on live site</div>
      </a>
    </div>

    <div class="tips">
      <div><strong>Sticky Resizable DevTools:</strong> Click <em>DevTools</em> in the top bar, then drag the left vertical handle to widen or shrink the panel.</div>
      <div><strong>JS Automation Popup:</strong> Click <em>Run JS</em> to write, save, and execute JavaScript snippets inside the active tab.</div>
      <div><strong>Android Jetpack Compose Project:</strong> Click <em>Android Kotlin</em> to inspect or download the full native Kotlin + Compose + WebView project as a ZIP.</div>
    </div>
  </div>
  ${bridge}
</body>
</html>`;
}
