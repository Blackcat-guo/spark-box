package com.sparkbox.webview

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 抖音聊天页选择器与注入脚本的唯一来源。页面改版时只改这里。
 *
 * 新版 IM SaaS 与旧版 semi-list 两套选择器并存：新版优先，旧版兜底。
 */
object DouyinDomScript {
    const val CHAT_URL = "https://www.douyin.com/chat"

    const val SAAS_ROW = "#sub-app [data-e2e=\"conversation-item\"]"
    const val SAAS_TITLE = ".conversationConversationItemtitle"
    const val SAAS_SCROLL = ".conversationConversationListwrapper"
    const val SAAS_INPUT = "#sub-app [data-e2e=\"msg-input\"] [contenteditable=\"true\"]"
    const val LEGACY_ROW = "#sub-app li.semi-list-item"
    const val LEGACY_TITLE = "[class*=\"item-header-name\"]"

    data class Conversation(val id: String, val name: String, val avatar: String)

    /** 收集当前账号的会话列表，返回 JSON 数组字符串。 */
    fun collectConversationsScript(): String = """
(function(){
  try {
    function find(root, sel) { return root.querySelector(sel); }
    var rows = Array.prototype.slice.call(document.querySelectorAll('$SAAS_ROW'));
    if (!rows.length) rows = Array.prototype.slice.call(document.querySelectorAll('$LEGACY_ROW'));
    var out = [];
    for (var i = 0; i < rows.length; i++) {
      var row = rows[i];
      var titleEl = find(row, '$SAAS_TITLE') || find(row, '$LEGACY_TITLE');
      var name = titleEl && titleEl.textContent ? titleEl.textContent.trim() : '';
      var idEl = row.querySelector('[data-conversation-id]');
      var id = row.getAttribute('data-conversation-id') ||
        (idEl ? idEl.getAttribute('data-conversation-id') : '') || row.id || '';
      var img = row.querySelector('img');
      var avatar = img ? (img.getAttribute('src') || '') : '';
      if (name) out.push({id: id, name: name, avatar: avatar});
    }
    return JSON.stringify(out);
  } catch (e) { return '[]'; }
})();
""".trimIndent()

    /** 向当前会话发送文本；立即返回初始 evidence，最终结果异步写入 window.__sparkboxSendResult。 */
    fun sendMessageScript(text: String): String {
        val textLiteral = JsonPrimitive(text).toString()
        return """
(function(){
  try {
    var input = document.querySelector('$SAAS_INPUT') || document.querySelector('#sub-app [contenteditable="true"]');
    if (!input) {
      window.__sparkboxSendResult = JSON.stringify({chat_ready:'false', echo:'false', login_hint:'输入框未找到，可能未打开聊天页'});
      return window.__sparkboxSendResult;
    }
    input.focus();
    var text = $textLiteral;
    var inserted = false;
    try { inserted = document.execCommand('insertText', false, text); } catch (e) { inserted = false; }
    if (!inserted) {
      input.textContent = text;
      input.dispatchEvent(new InputEvent('input', {bubbles:true, inputType:'insertText', data:text}));
    }
    var sent = false;
    var nodes = document.querySelectorAll('button, [role="button"]');
    for (var i = 0; i < nodes.length; i++) {
      var label = (nodes[i].innerText || '').trim();
      if (label === '发送') { nodes[i].click(); sent = true; break; }
    }
    if (!sent) {
      ['keydown', 'keyup'].forEach(function(type){
        input.dispatchEvent(new KeyboardEvent(type, {key:'Enter', code:'Enter', keyCode:13, which:13, bubbles:true}));
      });
      sent = true;
    }
    var start = Date.now();
    window.__sparkboxSendResult = JSON.stringify({chat_ready:'true', echo:'false', submitted:sent ? 'true' : 'false'});
    function poll() {
      var body = document.body ? document.body.innerText : '';
      var rate = /操作频繁|访问频繁|请求频繁|发送太频繁|稍后再试/.test(body);
      var login = /验证码|安全验证|请先登录/.test(body);
      var echo = false;
      var bubbles = document.querySelectorAll('[class*="message"], [class*="Message"], [data-e2e*="message"]');
      for (var j = 0; j < bubbles.length; j++) {
        var content = (bubbles[j].innerText || '').trim();
        if (content.indexOf(text) >= 0) { echo = true; break; }
      }
      window.__sparkboxSendResult = JSON.stringify({
        chat_ready:'true',
        echo: echo ? 'true' : 'false',
        login_hint: login ? '页面出现验证码或登录提示' : '',
        rate_limit: rate ? 'true' : 'false',
        submitted: sent ? 'true' : 'false'
      });
      var elapsed = Date.now() - start;
      if (!echo && !rate && !login && elapsed < 6000) { setTimeout(poll, 400); }
    }
    setTimeout(poll, 400);
    return window.__sparkboxSendResult;
  } catch (e) {
    return JSON.stringify({chat_ready:'false', echo:'false'});
  }
})();
""".trimIndent()
    }

    /** 读取 sendMessageScript 异步写入的最终 evidence（无则返回空串）。 */
    fun readSendResultScript(): String = "(window.__sparkboxSendResult || '')"

    /**
     * 点击 data-conversation-id 等于入参的会话行，并把点击到的 id/标题写入 window.__sparkboxActiveConversation。
     * 找不到行时返回 matched_id 为空。
     */
    fun selectConversationScript(conversationId: String): String {
        val idLiteral = JsonPrimitive(conversationId).toString()
        return """
(function(){
  try {
    var target = $idLiteral;
    var rows = document.querySelectorAll('#sub-app [data-e2e="conversation-item"]');
    if (!rows.length) rows = document.querySelectorAll('#sub-app li.semi-list-item');
    for (var i = 0; i < rows.length; i++) {
      var row = rows[i];
      var rid = row.getAttribute('data-conversation-id') || '';
      if (!rid) {
        var idNode = row.querySelector('[data-conversation-id]');
        if (idNode) rid = idNode.getAttribute('data-conversation-id') || '';
      }
      if (rid === target) {
        var titleEl = row.querySelector('$SAAS_TITLE') || row.querySelector('$LEGACY_TITLE');
        var title = titleEl && titleEl.textContent ? titleEl.textContent.trim() : '';
        try { row.scrollIntoView({block: 'center'}); } catch (e) {}
        row.click();
        var state = JSON.stringify({id: target, title: title});
        window.__sparkboxActiveConversation = state;
        return JSON.stringify({matched_id: target, matched_title: title});
      }
    }
    return JSON.stringify({matched_id: '', matched_title: '', error: 'conversation-not-found'});
  } catch (e) {
    return JSON.stringify({matched_id: '', matched_title: '', error: String(e)});
  }
})();
""".trimIndent()
    }

    /** 读取当前会话身份（selectConversationScript 写入的 id/标题；刚打开时可能为空）。 */
    fun readActiveConversationScript(): String = """
(function(){
  try {
    var raw = window.__sparkboxActiveConversation;
    if (!raw) return JSON.stringify({id: '', title: ''});
    var parsed = JSON.parse(raw);
    return JSON.stringify({id: parsed.id || '', title: parsed.title || ''});
  } catch (e) {
    return JSON.stringify({id: '', title: ''});
  }
})();
""".trimIndent()

    fun parseConversations(json: String): List<Conversation> {
        return try {
            val array = Json.parseToJsonElement(json).jsonArray
            array.mapNotNull { element ->
                val obj = element.jsonObject
                val name = obj["name"]?.jsonPrimitive?.contentOrNull
                if (name.isNullOrBlank()) return@mapNotNull null
                Conversation(
                    id = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    name = name,
                    avatar = obj["avatar"]?.jsonPrimitive?.contentOrNull.orEmpty()
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun parseEvidence(json: String): Map<String, String> {
        return try {
            val obj = Json.parseToJsonElement(json).jsonObject
            obj.mapValues { (_, value) -> value.jsonPrimitive.contentOrNull.orEmpty() }
        } catch (e: Exception) {
            emptyMap()
        }
    }
}
