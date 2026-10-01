const path = require('path');
const fs = require('fs');
const { spawn } = require('child_process');

fs.appendFileSync(path.resolve(__dirname, 'mcp-debug.log'), 'Invoked at ' + new Date().toISOString() + '\n');

// Đọc file .env từ thư mục gốc của dự án
const envPath = path.resolve(__dirname, '..', '.env');
if (fs.existsSync(envPath)) {
  const content = fs.readFileSync(envPath, 'utf8');
  content.split(/\r?\n/).forEach(line => {
    const trimmed = line.trim();
    if (trimmed && !trimmed.startsWith('#')) {
      const idx = trimmed.indexOf('=');
      if (idx !== -1) {
        const key = trimmed.substring(0, idx).trim();
        const val = trimmed.substring(idx + 1).trim();
        if (!process.env[key]) {
          process.env[key] = val;
        }
      }
    }
  });
}

// Tự động map các biến môi trường nếu cần
if (!process.env.ATLASSIAN_SITE_NAME && process.env.JIRA_URL) {
  process.env.ATLASSIAN_SITE_NAME = process.env.JIRA_URL.replace(/^https?:\/\//, '').replace(/\/.*$/, '');
}
if (!process.env.ATLASSIAN_USER_EMAIL && process.env.JIRA_USERNAME) {
  process.env.ATLASSIAN_USER_EMAIL = process.env.JIRA_USERNAME;
}
if (!process.env.ATLASSIAN_API_TOKEN && process.env.JIRA_API_TOKEN) {
  process.env.ATLASSIAN_API_TOKEN = process.env.JIRA_API_TOKEN;
}

// Khởi chạy MCP Server Jira Cloud
const isWin = process.platform === 'win32';
const cmd = isWin ? 'cmd.exe' : 'npx';
const args = isWin ? ['/c', 'npx', '-y', 'mcp-jira-cloud-server'] : ['-y', 'mcp-jira-cloud-server'];

const child = spawn(cmd, args, {
  stdio: 'inherit',
  env: process.env
});

child.on('exit', (code) => {
  process.exit(code || 0);
});
