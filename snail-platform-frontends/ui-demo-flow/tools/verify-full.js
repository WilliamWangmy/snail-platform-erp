const { chromium } = require('D:/workplace/node_modules/playwright-core');
const path = require('path');
const fs = require('fs');

(async () => {
  const dir = path.join(__dirname, '..');
  const outDir = path.join(dir, 'shots-full');
  fs.mkdirSync(outDir, { recursive: true });
  const browser = await chromium.launch({
    executablePath: 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
    headless: true,
  });
  const page = await browser.newPage({ viewport: { width: 1440, height: 900 } });
  const errors = [];
  page.on('pageerror', e => errors.push('PAGEERROR: ' + e.message));
  page.on('console', m => { if (m.type() === 'error') errors.push('CONSOLE: ' + m.text()); });

  await page.goto('file:///' + path.join(dir, 'index.html').replace(/\\/g, '/'), { waitUntil: 'networkidle', timeout: 60000 });
  await page.waitForSelector('.login-card', { timeout: 20000 });
  await page.screenshot({ path: path.join(outDir, '01-login.png'), fullPage: true });

  await page.click('.login-form-pane .submit-btn');
  await page.waitForSelector('.flow-shell', { timeout: 15000 });
  await page.waitForTimeout(500);
  await page.screenshot({ path: path.join(outDir, '02-home.png'), fullPage: true });

  const domain = async label => { await page.locator('.nav-item', { hasText: label }).click(); await page.waitForTimeout(250); };
  const nav = async (d, label, file) => {
    await domain(d);
    if (label) await page.locator('.aside-item', { hasText: label }).first().click();
    await page.waitForTimeout(300);
    await page.screenshot({ path: path.join(outDir, file), fullPage: true });
  };

  await nav('组织人事', '组织管理', '03-org.png');
  await page.locator('.panel-extra button', { hasText: '新建子组织' }).click();
  await page.waitForTimeout(200);
  await page.screenshot({ path: path.join(outDir, '03b-org-dialog.png') });
  await page.locator('.el-dialog__footer button:visible', { hasText: '取消' }).click();

  await nav('组织人事', '员工管理', '04-employee.png');
  await page.locator('.page-actions button', { hasText: '录入员工' }).click();
  await page.waitForTimeout(200);
  await page.screenshot({ path: path.join(outDir, '04b-onboard-dialog.png') });
  await page.locator('.el-dialog__footer button:visible', { hasText: '取消' }).click();

  await nav('身份权限', '角色权限', '05-role.png');
  await page.locator('.el-table button', { hasText: '配置权限' }).first().click();
  await page.waitForTimeout(250);
  await page.screenshot({ path: path.join(outDir, '05b-perm-dialog.png') });
  await page.locator('.el-dialog__footer button:visible', { hasText: '取消' }).click();

  await nav('身份权限', '账号管理', '06-account.png');
  await page.locator('.el-table button', { hasText: '重置密码' }).first().click();
  await page.waitForTimeout(200);
  await page.locator('.el-message-box__btns .el-button--primary').click();
  await page.waitForTimeout(250);
  await page.screenshot({ path: path.join(outDir, '06b-temp-pwd.png') });
  await page.locator('.el-dialog__footer button:visible', { hasText: '关闭' }).click();

  await nav('审批中心', '审批待办', '07-todo.png');
  await page.locator('.el-table button', { hasText: '驳回' }).first().click();
  await page.waitForTimeout(200);
  await page.screenshot({ path: path.join(outDir, '07b-handle-dialog.png') });
  await page.locator('.el-dialog__footer button:visible', { hasText: '取消' }).click();

  await nav('审批中心', '我发起的', '08-started.png');
  await page.locator('.page-actions button', { hasText: '发起审批' }).click();
  await page.waitForTimeout(200);
  await page.locator('.el-dialog__footer button:visible', { hasText: '取消' }).click();

  await nav('审批中心', '抄送我的', '09-cc.png');
  await nav('审批中心', '审批消息', '10-notify.png');
  await nav('审批中心', '流程模型', '11-models.png');
  await page.locator('.el-table button', { hasText: '简单配置' }).first().click();
  await page.waitForTimeout(200);
  await page.screenshot({ path: path.join(outDir, '11b-simple-dialog.png') });
  await page.locator('.el-dialog__footer button:visible', { hasText: '取消' }).click();

  await nav('审批中心', '审批管理', '12-admin.png');
  for (const t of ['运行实例', '调度作业', '审计日志', '租户配置', '远程服务', '流程模板']) {
    await page.locator('.sub-tab', { hasText: t }).first().click();
    await page.waitForTimeout(150);
    await page.screenshot({ path: path.join(outDir, '12-admin-' + t + '.png') });
  }

  // 主题设置抽屉 + 深色
  await page.locator('[title="主题设置"]').click();
  await page.waitForTimeout(250);
  await page.screenshot({ path: path.join(outDir, '13-theme-drawer.png') });
  await page.locator('.theme-card', { hasText: '夜航青' }).click();
  await page.locator('.el-drawer__close-btn:visible').click();
  await domain('平台总览');
  await page.waitForTimeout(500);
  await page.screenshot({ path: path.join(outDir, '14-home-dark.png'), fullPage: true });

  console.log('ERRORS:', errors.length ? errors.join('\n') : 'none');
  await browser.close();
})().catch(e => { console.error('FATAL', e); process.exit(1); });
