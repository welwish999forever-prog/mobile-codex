/* Only labels captured from the packaged HTML and explicit t() calls are translated. */
(() => {
  'use strict';
  const catalog = window.MobileCodexEnglish || {};
  let native = {};
  try { native = JSON.parse(window.Native?.locale?.() || '{}'); } catch {}
  const normalize = value => ['en','zh'].includes(value) ? value : 'system';
  let choice = native.choice === 'source' ? 'source' : normalize(native.choice || localStorage.getItem('language'));
  const deviceLanguage = native.systemLanguage || navigator.language || 'en';
  const language = () => { const code = (choice === 'system' ? deviceLanguage : choice).toLowerCase().split(/[-_]/)[0]; return choice === 'source' ? 'ko' : code === 'zh' ? 'zh' : 'en'; };
  const t = (key, args = {}) => {
    const value = language() === 'ko' ? key : (language() === 'zh' ? window.MobileCodexChinese?.[key] : null) ?? catalog[key] ?? key;
    return value.replace(/\{([a-zA-Z]+)\}/g, (token, name) => Object.hasOwn(args, name) ? String(args[name]) : token);
  };
  // Normalize known native status labels only. Never pass messages, paths or user data here.
  const known = new Map();
  for (const key of Object.keys(catalog)) {
    for (const value of [key,catalog[key],window.MobileCodexChinese?.[key]]) {
      if (value && !known.has(value)) known.set(value,key);
    }
  }
  const statusLabel = value => known.has(value) ? t(known.get(value)) : value;
  const bindings = [];
  const walk = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
  while (walk.nextNode()) {
    const node = walk.currentNode, raw = node.textContent, key = raw.trim();
    if (!catalog[key]) continue;
    bindings.push({node, key, raw, last:raw});
  }
  for (const node of document.querySelectorAll('*')) {
    for (const attribute of ['aria-label', 'title', 'placeholder', 'data-prompt']) {
      const key = node.getAttribute(attribute);
      if (catalog[key]) bindings.push({node, key, attribute, last:key});
    }
  }
  function apply() {
    document.documentElement.lang = language();
    const cn = document.querySelector('#language option[value="zh"]');
    if (cn) cn.textContent = language() === 'en' ? 'Simplified Chinese' : '简体中文';
    const voice = document.querySelector('#live-language option[value="zh"]');
    if (voice) voice.textContent = language()==='zh' ? '中文' : 'Chinese';
    document.querySelectorAll('option[value="en"]').forEach(o => { if(o.textContent==='English' || o.textContent==='英语') o.textContent=language()==='zh'?'英语':'English'; });
    for (const b of bindings) {
      if (!b.node.isConnected) continue;
      const current = b.attribute ? b.node.getAttribute(b.attribute) : b.node.textContent;
      // A dynamic label has taken ownership. Never overwrite its data with static text.
      if (current !== b.last) continue;
      const value = b.attribute ? t(b.key) : b.raw.replace(b.key, t(b.key));
      if (b.attribute) b.node.setAttribute(b.attribute, value); else b.node.textContent = value;
      b.last = value;
    }
  }
  window.MobileCodexLocale = {t, statusLabel, language, choice:() => choice, apply,
    set(value) { choice = normalize(value); apply(); try { localStorage.setItem('language', choice); } catch {} }};
  apply();
})();
