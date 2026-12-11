import express from 'express';
import fs from 'fs';
import path from 'path';
import dns from 'dns/promises';
import net from 'net';
import JSZip from 'jszip';
import { getIframeBridgeScript } from './src/bridge/iframeBridgeScript.ts';

const app = express();
const PORT = Number(process.env.PORT) || 3000;
const ANDROID_PROJECT_DIR = path.resolve(process.cwd(), 'android-project');

app.use(express.json({ limit: '1mb' }));

function isPrivateOrBlockedIp(ip: string): boolean {
  if (net.isIPv4(ip)) {
    const parts = ip.split('.').map(Number);
    if (parts.length !== 4 || parts.some((n) => Number.isNaN(n))) return true;
    const [a, b] = parts;
    if (a === 0 || a === 10 || a === 127) return true;
    if (a === 169 && b === 254) return true;
    if (a === 172 && b >= 16 && b <= 31) return true;
    if (a === 192 && b === 168) return true;
    if (a === 100 && b >= 64 && b <= 127) return true;
    if (a >= 224) return true;
    return false;
  }
  if (net.isIPv6(ip)) {
    const lower = ip.toLowerCase();
    if (
      lower === '::1' ||
      lower === '::' ||
      lower.startsWith('fe80:') ||
      lower.startsWith('fc') ||
      lower.startsWith('fd') ||
      lower.startsWith('::ffff:127.') ||
      lower.startsWith('::ffff:10.') ||
      lower.startsWith('::ffff:192.168.') ||
      lower.startsWith('::ffff:169.254.')
    ) {
      return true;
    }
    return false;
  }
  return true;
}

async function validatePublicHttpUrl(rawUrl: string): Promise<URL> {
  let parsed: URL;
  try {
    parsed = new URL(rawUrl);
  } catch {
    throw new Error('Invalid URL format');
  }
  if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
    throw new Error('Only http and https URLs are supported');
  }
  const hostname = parsed.hostname.toLowerCase();
  if (
    !hostname ||
    hostname === 'localhost' ||
    hostname.endsWith('.local') ||
    hostname.endsWith('.internal') ||
    hostname === 'metadata.google.internal'
  ) {
    throw new Error('Restricted host address');
  }

  if (net.isIP(hostname)) {
    if (isPrivateOrBlockedIp(hostname)) {
      throw new Error('Restricted IP address');
    }
    return parsed;
  }

  const records = await dns.lookup(hostname, { all: true });
  if (!records || records.length === 0) {
    throw new Error('Unable to resolve hostname');
  }
  for (const rec of records) {
    if (isPrivateOrBlockedIp(rec.address)) {
      throw new Error('Target resolves to a restricted network address');
    }
  }
  return parsed;
}

async function fetchWithSafeRedirects(startUrl: string, maxRedirects = 3): Promise<{ response: Response; finalUrl: string }> {
  let currentUrl = startUrl;
  for (let i = 0; i <= maxRedirects; i++) {
    const validated = await validatePublicHttpUrl(currentUrl);
    const res = await fetch(validated.toString(), {
      method: 'GET',
      redirect: 'manual',
      signal: AbortSignal.timeout(10000),
      headers: {
        'User-Agent': 'Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36',
        Accept: 'text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8',
        'Accept-Language': 'en-US,en;q=0.9',
      },
    });

    if (res.status >= 300 && res.status < 400) {
      const location = res.headers.get('location');
      if (!location) break;
      currentUrl = new URL(location, validated.toString()).toString();
      continue;
    }

    return { response: res, finalUrl: validated.toString() };
  }
  throw new Error('Too many redirects');
}

function collectFilesRecursively(baseDir: string, currentDir: string, results: Array<{ path: string; content: string }> = []) {
  const entries = fs.readdirSync(currentDir, { withFileTypes: true });
  for (const entry of entries) {
    const resolved = path.resolve(currentDir, entry.name);
    if (!resolved.startsWith(baseDir + path.sep)) continue;
    if (entry.isDirectory()) {
      collectFilesRecursively(baseDir, resolved, results);
    } else if (entry.isFile()) {
      const rel = path.relative(baseDir, resolved).replace(/\\/g, '/');
      results.push({
        path: rel,
        content: fs.readFileSync(resolved, 'utf8'),
      });
    }
  }
  return results;
}

function escapeHtml(value: string): string {
  return value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

app.get('/api/proxy', async (req, res) => {
  const rawUrl = typeof req.query.url === 'string' ? req.query.url.trim() : '';
  const tabId = typeof req.query.tabId === 'string' ? req.query.tabId.slice(0, 64) : 'default';

  if (!rawUrl) {
    res.status(400).send('Missing url query parameter');
    return;
  }

  try {
    const { response, finalUrl } = await fetchWithSafeRedirects(rawUrl);
    const contentType = (response.headers.get('content-type') || 'text/html').toLowerCase();

    const buffer = Buffer.from(await response.arrayBuffer());
    if (buffer.byteLength > 4 * 1024 * 1024) {
      res.status(413).send('Page exceeds 4MB preview limit');
      return;
    }

    if (contentType.includes('text/html') || contentType.includes('application/xhtml+xml')) {
      let html = buffer.toString('utf8');
      // Strip frame-blocking meta CSP tags if present
      html = html.replace(/<meta[^>]*http-equiv=["']?content-security-policy["']?[^>]*>/gi, '');

      const safeBase = `<base href="${escapeHtml(finalUrl)}" />`;
      const bridgeScript = getIframeBridgeScript(tabId, finalUrl);

      if (/<head[^>]*>/i.test(html)) {
        html = html.replace(/<head[^>]*>/i, (match) => `${match}\n${safeBase}`);
      } else {
        html = `<head>${safeBase}</head>${html}`;
      }

      if (/<\/body>/i.test(html)) {
        html = html.replace(/<\/body>/i, `${bridgeScript}\n</body>`);
      } else {
        html = `${html}\n${bridgeScript}`;
      }

      res.setHeader('Content-Type', 'text/html; charset=utf-8');
      res.setHeader('Cache-Control', 'no-store');
      res.status(response.status).send(html);
      return;
    }

    // Plain text / JSON fallback rendered cleanly with bridge so DevTools & JS still work
    if (contentType.includes('application/json') || contentType.includes('text/plain')) {
      const textContent = buffer.toString('utf8');
      const wrapped = `<!doctype html><html><head><meta charset="utf-8"><title>${escapeHtml(finalUrl)}</title><style>body{margin:0;padding:16px;background:#0f172a;color:#e2e8f0;font-family:monospace;font-size:13px;white-space:pre-wrap;word-break:break-word;}</style></head><body><pre>${escapeHtml(textContent)}</pre>${getIframeBridgeScript(tabId, finalUrl)}</body></html>`;
      res.setHeader('Content-Type', 'text/html; charset=utf-8');
      res.status(response.status).send(wrapped);
      return;
    }

    res.setHeader('Content-Type', contentType);
    res.status(response.status).send(buffer);
  } catch (err) {
    const message = err instanceof Error ? err.message : 'Unable to load URL';
    const errorHtml = `<!doctype html>
<html>
<head>
  <meta charset="utf-8" />
  <title>Unable to load page</title>
  <style>
    body { margin: 0; font-family: system-ui, sans-serif; background: #0f172a; color: #e2e8f0; display: grid; place-items: center; min-height: 100vh; padding: 24px; }
    .box { max-width: 480px; border: 1px solid #334155; background: #1e293b; border-radius: 12px; padding: 24px; }
    h1 { font-size: 18px; margin: 0 0 8px; }
    p { font-size: 14px; color: #94a3b8; line-height: 1.5; margin: 0 0 12px; }
    code { font-size: 12px; background: #0f172a; padding: 4px 8px; border-radius: 6px; display: block; color: #f87171; word-break: break-all; }
  </style>
</head>
<body>
  <div class="box">
    <h1>Page could not be loaded</h1>
    <p>This site could not be fetched through the web preview proxy. In the native Android Jetpack Compose WebView build, sites load directly on the device without proxy restrictions.</p>
    <code>${escapeHtml(message)}</code>
  </div>
  ${getIframeBridgeScript(tabId, rawUrl)}
</body>
</html>`;
    res.setHeader('Content-Type', 'text/html; charset=utf-8');
    res.status(502).send(errorHtml);
  }
});

app.get('/api/android-files', (_req, res) => {
  try {
    if (!fs.existsSync(ANDROID_PROJECT_DIR)) {
      res.status(404).json({ error: 'Android project source directory not found' });
      return;
    }
    const files = collectFilesRecursively(ANDROID_PROJECT_DIR, ANDROID_PROJECT_DIR);
    files.sort((a, b) => a.path.localeCompare(b.path));
    res.json({ files });
  } catch (err) {
    res.status(500).json({ error: err instanceof Error ? err.message : 'Failed to list files' });
  }
});

app.get('/api/download-android-project', async (_req, res) => {
  try {
    if (!fs.existsSync(ANDROID_PROJECT_DIR)) {
      res.status(404).json({ error: 'Android project source directory not found' });
      return;
    }
    const zip = new JSZip();
    const files = collectFilesRecursively(ANDROID_PROJECT_DIR, ANDROID_PROJECT_DIR);
    for (const file of files) {
      zip.file(`KiteDevBrowser/${file.path}`, file.content);
    }
    const buffer = await zip.generateAsync({ type: 'nodebuffer', compression: 'DEFLATE' });
    res.setHeader('Content-Type', 'application/zip');
    res.setHeader('Content-Disposition', 'attachment; filename="kitedev-browser-android.zip"');
    res.send(buffer);
  } catch (err) {
    res.status(500).json({ error: err instanceof Error ? err.message : 'Failed to package ZIP' });
  }
});

async function startServer() {
  if (process.env.NODE_ENV !== 'production') {
    const { createServer: createViteServer } = await import('vite');
    const vite = await createViteServer({
      server: { middlewareMode: true },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  } else {
    const distDir = path.resolve(process.cwd(), 'dist');
    app.use(express.static(distDir));
    app.get('*', (_req, res) => {
      res.sendFile(path.join(distDir, 'index.html'));
    });
  }

  app.listen(PORT, '0.0.0.0', () => {
    console.log(`Server running on http://0.0.0.0:${PORT}`);
  });
}

startServer();
