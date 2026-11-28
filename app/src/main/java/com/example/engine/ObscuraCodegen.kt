package com.example.engine

enum class CodegenTarget(val label: String, val extension: String) {
    PLAYWRIGHT("Playwright", "spec.mjs"),
    PUPPETEER("Puppeteer", "mjs"),
    CDP("Raw CDP", "cdp.mjs")
}

/**
 * Generates executable Playwright, Puppeteer, and Chrome DevTools Protocol (CDP)
 * automation scripts from Obscura's Visual Workflow steps.
 */
object ObscuraCodegen {

    fun generate(
        target: CodegenTarget,
        steps: List<WorkflowStep>,
        profile: BrowserProfile,
        emulation: EmulationConfig
    ): String {
        return when (target) {
            CodegenTarget.PLAYWRIGHT -> generatePlaywright(steps, profile, emulation)
            CodegenTarget.PUPPETEER -> generatePuppeteer(steps, profile, emulation)
            CodegenTarget.CDP -> generateCdp(steps, profile, emulation)
        }
    }

    private fun generatePlaywright(
        steps: List<WorkflowStep>,
        profile: BrowserProfile,
        emulation: EmulationConfig
    ): String {
        val width = emulation.viewport.maxWidthDp ?: 1440
        val height = if (width <= 420) 844 else 900
        val scheme = emulation.colorScheme.label.lowercase()
        val reducedMotion = if (emulation.reducedMotion) "reduce" else "no-preference"
        val body = buildString {
            steps.forEachIndexed { idx, step ->
                val p = escapeJs(step.parameter)
                appendLine("  // Step ${idx + 1}: ${step.action.label}")
                when (step.action) {
                    WorkflowActionType.NAVIGATE ->
                        appendLine("  await page.goto('$p', { waitUntil: 'domcontentloaded' });")
                    WorkflowActionType.WAIT -> {
                        val ms = step.parameter.toLongOrNull() ?: 800L
                        appendLine("  await page.waitForTimeout($ms);")
                    }
                    WorkflowActionType.CSS_QUERY -> {
                        appendLine("  const matches_${idx + 1} = await page.locator('$p').allTextContents();")
                        appendLine("  console.log('CSS [$p]:', matches_${idx + 1}.length, matches_${idx + 1}.slice(0, 5));")
                    }
                    WorkflowActionType.AI_EXTRACT -> {
                        appendLine("  const pageText_${idx + 1} = await page.locator('body').innerText();")
                        appendLine("  // Send pageText_${idx + 1} to Obscura MCP Agent with prompt: '$p'")
                        appendLine("  console.log('AI Extract Task:', '$p', 'chars:', pageText_${idx + 1}.length);")
                    }
                    WorkflowActionType.EXPORT -> {
                        appendLine("  await fs.writeFile('$p', JSON.stringify({ url: page.url(), title: await page.title() }, null, 2));")
                    }
                }
                appendLine()
            }
        }
        return """
import { chromium } from 'playwright';
import fs from 'node:fs/promises';

(async () => {
  const browser = await chromium.launch({ headless: true });
  const context = await browser.newContext({
    userAgent: '${escapeJs(profile.userAgent)}',
    viewport: { width: $width, height: $height },
    colorScheme: '$scheme',
    reducedMotion: '$reducedMotion'
  });
  const page = await context.newPage();

$body  await browser.close();
})();
        """.trimIndent()
    }

    private fun generatePuppeteer(
        steps: List<WorkflowStep>,
        profile: BrowserProfile,
        emulation: EmulationConfig
    ): String {
        val width = emulation.viewport.maxWidthDp ?: 1440
        val height = if (width <= 420) 844 else 900
        val scheme = emulation.colorScheme.label.lowercase()
        val body = buildString {
            steps.forEachIndexed { idx, step ->
                val p = escapeJs(step.parameter)
                appendLine("  // Step ${idx + 1}: ${step.action.label}")
                when (step.action) {
                    WorkflowActionType.NAVIGATE ->
                        appendLine("  await page.goto('$p', { waitUntil: 'networkidle2' });")
                    WorkflowActionType.WAIT -> {
                        val ms = step.parameter.toLongOrNull() ?: 800L
                        appendLine("  await new Promise(r => setTimeout(r, $ms));")
                    }
                    WorkflowActionType.CSS_QUERY -> {
                        appendLine("  const items_${idx + 1} = await page.${'$'}${'$'}eval('$p', els => els.map(e => e.textContent.trim()));")
                        appendLine("  console.log('CSS [$p]:', items_${idx + 1}.length);")
                    }
                    WorkflowActionType.AI_EXTRACT -> {
                        appendLine("  const bodyText_${idx + 1} = await page.evaluate(() => document.body.innerText);")
                        appendLine("  console.log('MCP AI Extract:', '$p', bodyText_${idx + 1}.slice(0, 200));")
                    }
                    WorkflowActionType.EXPORT -> {
                        appendLine("  await fs.writeFile('$p', JSON.stringify({ url: page.url(), title: await page.title() }, null, 2));")
                    }
                }
                appendLine()
            }
        }
        return """
import puppeteer from 'puppeteer';
import fs from 'node:fs/promises';

(async () => {
  const browser = await puppeteer.launch({ headless: 'new' });
  const page = await browser.newPage();
  await page.setUserAgent('${escapeJs(profile.userAgent)}');
  await page.setViewport({ width: $width, height: $height });
  await page.emulateMediaFeatures([{ name: 'prefers-color-scheme', value: '$scheme' }]);

$body  await browser.close();
})();
        """.trimIndent()
    }

    private fun generateCdp(
        steps: List<WorkflowStep>,
        profile: BrowserProfile,
        emulation: EmulationConfig
    ): String {
        val width = emulation.viewport.maxWidthDp ?: 1440
        val height = if (width <= 420) 844 else 900
        val scheme = emulation.colorScheme.label.lowercase()
        val body = buildString {
            steps.forEachIndexed { idx, step ->
                val p = escapeJs(step.parameter)
                appendLine("  // Step ${idx + 1}: ${step.action.label}")
                when (step.action) {
                    WorkflowActionType.NAVIGATE ->
                        appendLine("  await send('Page.navigate', { url: '$p' });")
                    WorkflowActionType.WAIT -> {
                        val ms = step.parameter.toLongOrNull() ?: 800L
                        appendLine("  await new Promise(r => setTimeout(r, $ms));")
                    }
                    WorkflowActionType.CSS_QUERY ->
                        appendLine("  console.log(await send('Runtime.evaluate', { expression: \"Array.from(document.querySelectorAll('$p')).map(n => n.textContent.trim())\", returnByValue: true }));")
                    WorkflowActionType.AI_EXTRACT ->
                        appendLine("  console.log('MCP AI Extract Prompt:', '$p');")
                    WorkflowActionType.EXPORT ->
                        appendLine("  await fs.writeFile('$p', JSON.stringify({ exportedAt: Date.now() }, null, 2));")
                }
                appendLine()
            }
        }
        return """
// Obscura Raw Chrome DevTools Protocol (obscura-cdp) Session Script
import fs from 'node:fs/promises';

const CDP_WS_URL = process.env.OBSCURA_CDP_URL || 'ws://127.0.0.1:9222/devtools/page/TARGET_ID';
const ws = new WebSocket(CDP_WS_URL);
let seq = 1;
const pending = new Map();
ws.onmessage = (e) => {
  const msg = JSON.parse(e.data);
  if (msg.id && pending.has(msg.id)) { pending.get(msg.id)(msg.result); pending.delete(msg.id); }
};
const send = (method, params = {}) => new Promise((resolve) => {
  const id = seq++; pending.set(id, resolve);
  ws.send(JSON.stringify({ id, method, params }));
});

ws.onopen = async () => {
  await send('Page.enable');
  await send('Network.setUserAgentOverride', { userAgent: '${escapeJs(profile.userAgent)}' });
  await send('Emulation.setDeviceMetricsOverride', { width: $width, height: $height, deviceScaleFactor: 2, mobile: ${width <= 420} });
  await send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-color-scheme', value: '$scheme' }] });

$body  ws.close();
};
        """.trimIndent()
    }

    private fun escapeJs(raw: String): String =
        raw.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "\\n")
}
