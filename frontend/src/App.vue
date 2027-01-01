<script setup>
import { ref, computed, onMounted, nextTick } from "vue";
import RecordDrawer from "./RecordDrawer.vue";
import StatusText from "./StatusText.vue";
import {
  forms,
  labels,
  columns,
  menus,
  filters,
  numeric,
  show,
  transactions,
} from "./forms.js";
const portal = !location.pathname.endsWith("admin.html");
const user = ref(),
  shop = ref({}),
  ready = ref(false),
  notice = ref(""),
  error = ref(""),
  waiting = ref(false),
  login = ref(""),
  password = ref("");
const admin = computed(() => user.value?.kind === "admin");
const menu = ref(false),
  kind = ref(portal ? "mine" : "cards"),
  detail = ref(),
  result = ref(),
  busy = ref(false),
  failure = ref(""),
  table = ref();
const first = computed(() => Object.keys(columns[kind.value])[0]);
const query = () => ({ q: "", state: "", date: "" });
const draft = ref(query()),
  applied = ref(query());
const visible = computed(() =>
  Object.entries(menus).filter(
    ([k]) => admin.value || ["cards", "ledger"].includes(k),
  ),
);
const editor = ref(),
  op = ref(""),
  record = ref({}),
  form = ref({}),
  issue = ref(""),
  saving = ref(false);
const fields = computed(
  () => forms[op.value]?.filter((k) => k !== "tier" || admin.value) || [],
);
const deal = computed(() => transactions.includes(op.value));
const channel = new BroadcastChannel("memberdesk.session");
channel.onmessage = () => {
  if (user.value) {
    clear();
    error.value = "登录状态已变更，请重新登录";
  }
};
let generation = 0;
function clear() {
  generation++;
  user.value = null;
  result.value = null;
  detail.value = null;
  editor.value?.close();
  menu.value = false;
  notice.value = "";
  password.value = "";
  form.value = {};
  record.value = {};
  login.value = "";
  shop.value = {};
}
async function api(path, data) {
  const res = await fetch("/api/" + path, {
    method: data ? "POST" : "GET",
    headers: {
      "Content-Type": "application/json",
      "X-MemberDesk": "1",
      ...(user.value ? { "X-Account": user.value.login } : {}),
    },
    body: data ? JSON.stringify(data) : null,
    signal: AbortSignal.timeout(12000),
  });
  const text = await res.json().catch(() => null);
  if (res.status === 401 && path !== "login") {
    clear();
    error.value = "登录已失效，请重新登录";
  }
  if (!res.ok || !text)
    throw new Error(
      text?.message ||
        (res.status === 429
          ? "请求频繁，请稍后重试"
          : "未收到确认，请核对流水后重试"),
    );
  return text;
}
async function session(initial = false) {
  waiting.value = true;
  error.value = "";
  try {
    if (!initial)
      await api("login", {
        login: login.value,
        password: password.value,
        mode: portal ? "member" : "staff",
      });
    if (!initial) channel.postMessage("login");
    const s = await api("session");
    if ((s.user.kind === "member") !== portal) {
      error.value = "请从对应入口登录";
      return;
    }
    user.value = s.user;
    shop.value = s.shop;
    password.value = "";
    navigate(portal ? "mine" : "cards");
  } catch (e) {
    if (!initial || !e.message.includes("失效")) error.value = e.message;
    else error.value = "";
  } finally {
    ready.value = true;
    waiting.value = false;
  }
}
async function logout() {
  try {
    await api("logout", {});
    channel.postMessage("logout");
    clear();
    error.value = "";
  } catch (e) {
    error.value = e.message;
  }
}
onMounted(() => session(true));
function navigate(k, q = "") {
  kind.value = k;
  menu.value = false;
  notice.value = "";
  result.value = null;
  detail.value = null;
  draft.value = { ...query(), q };
  applied.value = { ...draft.value };
  window.scrollTo(0, 0);
  load(1);
}
async function load(page, reset = true) {
  const n = ++generation;
  busy.value = true;
  failure.value = "";
  try {
    const data = await api(
      "page?" +
        new URLSearchParams({ ...applied.value, kind: kind.value, page }),
    );
    if (n !== generation) return;
    result.value = data;
    if (reset) {
      if (table.value) table.value.scrollTop = 0;
      window.scrollTo(0, 0);
    }
  } catch (e) {
    if (n === generation) failure.value = e.message;
  } finally {
    if (n === generation) busy.value = false;
  }
}
function search(reset = false) {
  if (reset) draft.value = query();
  applied.value = { ...draft.value };
  notice.value = "";
  load(1);
}
function historyFor(row) {
  navigate("ledger", row.login);
}
function actions(row) {
  if (kind.value === "staff")
    return [row.state === "启用" ? "停用" : "启用", "重置密码"];
  if (
    kind.value === "ledger" &&
    admin.value &&
    row.state === "已入账" &&
    !row.original
  )
    return ["冲正"];
  if (kind.value === "cards")
    return [
      ...(row.state === "正常" ? ["消费", "储值", "兑换"] : []),
      ...(admin.value
        ? ["编辑会员", row.state === "正常" ? "冻结" : "解冻", "重置密码"]
        : []),
    ];
  return [];
}
function edit(action, row = {}) {
  op.value = action;
  record.value = row;
  issue.value = "";
  form.value = {
    tier: "普通卡",
    ...Object.fromEntries(
      fields.value.map((k) => [
        k,
        deal.value ? "" : (row[k] ?? (k === "tier" ? "普通卡" : "")),
      ]),
    ),
  };
  if (deal.value) form.value.ref = crypto.randomUUID();
  nextTick(() => editor.value.showModal());
}
async function save() {
  if (saving.value) return;
  const row = record.value,
    action = op.value;
  saving.value = true;
  issue.value = "";
  try {
    const response = await api("command", {
      op: action,
      id: action === "冲正" ? row.member : row.id,
      original: action === "冲正" ? row.id : undefined,
      ...form.value,
    });
    editor.value.close();
    form.value = {};
    detail.value = null;
    if (action === "改密") {
      channel.postMessage("logout");
      clear();
      error.value = "密码已修改，请重新登录";
      return;
    }
    if (action === "门店设置") shop.value = (await api("session")).shop;
    notice.value =
      action +
      "成功" +
      (response.login
        ? " · " + response.login
        : response.id
          ? " · 流水 #" +
            response.id +
            " · 余额 ¥" +
            show(response, "balance") +
            " · 积分 " +
            response.points
          : "");
    await load(result.value?.page || 1, false);
  } catch (e) {
    issue.value =
      e.name === "Error"
        ? e.message
        : "未收到确认，请先核对流水，重试请保留原请求号";
  } finally {
    saving.value = false;
  }
}
</script>
<template>
  <header class="topbar">
    <button
      v-if="user && !portal"
      class="menu-toggle"
      aria-label="打开菜单"
      @click="menu = !menu"
    >
      <i class="next-icon next-icon-menu next-medium" aria-hidden="true"></i>
    </button>
    <a class="brand" href="https://www.zhuatech.cn/"
      >知华科技<span>{{ portal ? "我的会员卡" : "会员管理系统" }}</span></a
    >
    <div class="spacer"></div>
    <template v-if="user"
      ><small>{{ user.label }}</small
      ><button class="link" @click="edit('改密')">改密</button
      ><button class="link" @click="logout">退出</button></template
    >
    <a v-else :href="portal ? '/admin.html' : '/'">{{
      portal ? "门店登录" : "会员查卡"
    }}</a>
  </header>
  <main v-if="!user" class="login-page">
    <form v-if="ready" class="login-content" @submit.prevent="session()">
      <h1>{{ portal ? "会员查卡" : "门店登录" }}</h1>
      <label
        >{{ portal ? "会员卡号" : "账号"
        }}<input
          v-model.trim="login"
          autocomplete="username"
          required
          maxlength="32"
      /></label>
      <label
        >密码<input
          v-model="password"
          type="password"
          autocomplete="current-password"
          required
          maxlength="72"
      /></label>
      <p v-if="error" role="alert">{{ error }}</p>
      <button class="primary" :disabled="waiting">
        {{ waiting ? "正在登录…" : "登录" }}
      </button>
    </form>
  </main>
  <template v-else>
    <div v-if="menu" class="shade" @click="menu = false"></div>
    <nav v-if="!portal" class="sidebar" :class="{ open: menu }">
      <h2>{{ shop.title }}</h2>
      <button
        v-for="[k, title] in visible"
        :key="k"
        :class="{ active: kind === k }"
        @click="navigate(k)"
      >
        {{ title }}
      </button>
    </nav>
    <main :class="portal ? 'self' : 'workspace'">
      <div v-if="!portal" class="breadcrumb">
        <button class="link" @click="navigate('cards')">工作台</button> /
        {{ menus[kind] }}
      </div>
      <section v-if="portal && result?.card && !failure" class="pass">
        <svg
          aria-hidden="true"
          viewBox="0 0 360 160"
          preserveAspectRatio="none"
        >
          <path
            v-for="i in 22"
            :key="i"
            :d="
              'M' +
              (135 + i * 4) +
              ' 170 C 295 ' +
              (160 - i * 6) +
              ' 335 ' +
              (154 - i * 9) +
              ' 375 ' +
              (100 - i * 5)
            "
          />
        </svg>
        <div>
          {{ shop.title
          }}<span>{{ result.card.tier }} · {{ result.card.state }}</span>
        </div>
        <div class="figures">
          <div>
            余额（元）<strong>{{ show(result.card, "balance") }}</strong>
          </div>
          <div>
            {{ result.card.state === "正常" ? "可用积分" : "积分余额"
            }}<strong>{{ result.card.points }}</strong>
          </div>
        </div>
        <div>
          {{ result.card.label }}<span>{{ result.card.login }}</span>
        </div>
      </section>
      <p v-if="portal" class="address">{{ shop.address }}</p>
      <div class="heading">
        <h1>{{ portal ? "我的流水" : menus[kind] }}</h1>
        <button
          v-if="kind === 'staff'"
          class="primary"
          @click="edit('添加店员')"
        >
          添加店员
        </button>
        <button
          v-if="admin && kind === 'cards'"
          class="setup"
          @click="edit('门店设置', shop)"
        >
          门店设置
        </button>
        <button v-if="kind === 'cards'" class="primary" @click="edit('开卡')">
          开卡
        </button>
      </div>
      <p v-if="error" role="alert">{{ error }}</p>
      <p v-if="notice" role="status">{{ notice }}</p>
      <form class="filters" @submit.prevent="search()">
        <input
          v-if="!portal"
          v-model.trim="draft.q"
          aria-label="关键词"
          type="search"
          maxlength="60"
          :placeholder="
            {
              cards: '姓名、手机号或卡号',
              ledger: '会员、卡号、流水号或摘要',
              audit: '操作人、动作或对象',
              staff: '姓名或账号',
            }[kind]
          "
        />
        <select v-model="draft.state" aria-label="状态">
          <option value="">
            {{ ["ledger", "mine"].includes(kind) ? "全部业务" : "全部状态" }}
          </option>
          <option v-for="v in filters[kind]" :key="v">{{ v }}</option>
        </select>
        <input
          v-if="['ledger', 'audit', 'mine'].includes(kind)"
          v-model="draft.date"
          type="date"
          aria-label="营业日（北京时间）"
        />
        <button class="primary" :disabled="busy">查询</button
        ><button type="button" @click="search(true)">重置</button>
      </form>
      <section class="results" :aria-busy="busy">
        <p v-if="failure" role="alert">
          读取失败，{{ failure }}
          <button class="link" @click="load(result?.page || 1)">重试</button>
        </p>
        <template v-else-if="result">
          <div v-if="kind === 'ledger'" class="metrics">
            <div
              v-for="(title, k) in {
                deposits: '储值原额（元）',
                spent: '消费原额（元）',
                net: '余额净变动（元）',
                score: '积分净变动',
              }"
              :key="k"
            >
              {{ title }}<strong>{{ show(result.summary, k) }}</strong>
            </div>
          </div>
          <div ref="table" class="desktop-record-table">
            <table>
              <thead>
                <tr>
                  <th
                    v-for="(title, k) in columns[kind]"
                    :key="k"
                    :class="{ number: numeric.includes(k) }"
                  >
                    {{ title }}
                  </th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in result.rows" :key="row.id">
                  <td
                    v-for="(_, k) in columns[kind]"
                    :key="k"
                    :class="{ number: numeric.includes(k) }"
                  >
                    <template v-if="k === first"
                      ><button class="link name" @click="detail = row">
                        {{ row[k] }}</button
                      ><small class="code-line">{{
                        first === "label" ? row.login : "#" + row.id
                      }}</small></template
                    >
                    <StatusText
                      v-else-if="k === 'state'"
                      :text="row.state"
                    /><template v-else>{{ show(row, k) }}</template>
                  </td>
                  <td>
                    <div class="row-actions">
                      <button class="link" @click="detail = row">查看</button
                      ><button
                        v-for="a in actions(row).slice(0, 2)"
                        :key="a"
                        class="link"
                        @click="edit(a, row)"
                      >
                        {{ a }}
                      </button>
                    </div>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <div class="mobile-record-list">
            <article v-for="row in result.rows" :key="row.id">
              <div class="mobile-record-heading">
                <button class="link name" @click="detail = row">
                  {{ row[first] }}</button
                ><StatusText :text="row.state" />
              </div>
              <small class="code-line">{{
                first === "label" ? row.login : "#" + row.id
              }}</small>
              <p class="summary">
                <span v-for="k in Object.keys(columns[kind]).slice(2)" :key="k"
                  >{{ columns[kind][k] }} {{ show(row, k) }}</span
                >
              </p>
              <div class="row-actions">
                <button class="link" @click="detail = row">查看</button
                ><button
                  v-for="a in actions(row).slice(0, 2)"
                  :key="a"
                  class="link"
                  @click="edit(a, row)"
                >
                  {{ a }}
                </button>
              </div>
            </article>
          </div>
          <p v-if="!result.rows.length" class="empty">
            {{
              Object.values(applied).some(Boolean) ? "无匹配记录" : "暂无记录"
            }}
          </p>
          <div v-else class="pager">
            共 {{ result.summary.total }} 条<button
              :disabled="busy || result.page === 1"
              @click="load(result.page - 1)"
            >
              上一页
            </button>
            <span
              >{{ result.page }} /
              {{ Math.ceil(result.summary.total / 10) }}</span
            ><button
              :disabled="busy || result.page * 10 >= result.summary.total"
              @click="load(result.page + 1)"
            >
              下一页
            </button>
          </div>
        </template>
        <p v-if="busy" class="loading" role="status">正在加载…</p>
      </section>
      <footer class="app-footer">
        上海如静知华信息科技有限公司 ·
        <a href="https://www.zhuatech.cn/">知华科技</a>
      </footer>
    </main>
    <RecordDrawer v-if="detail" :title="detail[first]" @close="detail = null">
      <div class="detail-context">
        {{ portal ? "我的流水" : menus[kind]
        }}<StatusText :text="detail.state" />
      </div>
      <div class="detail-meta">
        {{ first === "label" ? detail.login : "编号 #" + detail.id }}
      </div>
      <div class="action-bar">
        <button v-if="kind === 'cards'" @click="historyFor(detail)">
          查流水
        </button>
        <button
          v-for="(a, i) in actions(detail)"
          :key="a"
          :class="{ primary: !i }"
          @click="edit(a, detail)"
        >
          {{ a }}
        </button>
      </div>
      <div class="details-grid">
        <template
          v-for="(title, k) in {
            ...columns[kind],
            ...(kind === 'ledger'
              ? { login: '卡号', memo: '业务摘要', request_id: '请求号' }
              : {}),
            ...(detail.original ? { original: '原单号' } : {}),
            ...(detail.reversal ? { reversal: '冲正单号' } : {}),
          }"
          :key="k"
          ><div class="muted">{{ title }}</div>
          <div>{{ show(detail, k) }}</div></template
        >
      </div>
    </RecordDrawer>
    <dialog
      ref="editor"
      class="editor"
      aria-labelledby="form-title"
      @cancel="saving && $event.preventDefault()"
    >
      <form @submit.prevent="save">
        <h2 id="form-title">{{ op }} {{ record.label || "" }}</h2>
        <div class="editor-body">
          <p v-if="record.login" class="context">
            {{ record.login }}　<template
              v-if="record.balance != null && op !== '冲正'"
              >余额 ¥{{ show(record, "balance") }}　积分
              {{ record.points }}</template
            >
          </p>
          <p v-if="op === '冲正'" class="context">
            原单 #{{ record.id }} · {{ record.operation }}
            {{ show(record, "delta") }} 元 /
            {{ show(record, "earned") }} 积分。将按原单反向入账。
          </p>
          <p v-if="!fields.length">
            {{
              {
                冻结: "冻结后暂停所有交易，仍可查卡",
                解冻: "恢复该卡交易",
                停用: "停用后该店员不能登录",
                启用: "恢复该店员登录",
              }[op]
            }}
          </p>
          <label v-for="k in fields" :key="k"
            ><span>{{ labels[k] }}</span>
            <select v-if="k === 'tier'" v-model="form[k]" required>
              <option>普通卡</option>
              <option>银卡</option>
              <option>金卡</option>
            </select>
            <input
              v-else
              v-model="form[k]"
              :name="k"
              :type="['password', 'current'].includes(k) ? 'password' : 'text'"
              :autocomplete="k === 'password' ? 'new-password' : 'off'"
              required
              :maxlength="
                {
                  label: 40,
                  phone: 11,
                  memo: 100,
                  address: 120,
                  title: 60,
                  login: 24,
                }[k] || 72
              "
              :minlength="k === 'password' ? 10 : 1"
              :inputmode="
                k === 'amount'
                  ? 'decimal'
                  : ['phone', 'points'].includes(k)
                    ? 'numeric'
                    : 'text'
              "
          /></label>
          <small v-if="deal" class="ref">请求号 {{ form.ref }}</small>
          <p v-if="issue" role="alert">{{ issue }}</p>
        </div>
        <div class="bar">
          <button class="primary" :disabled="saving">
            {{ saving ? "提交中…" : "确认" + op }}</button
          ><button type="button" :disabled="saving" @click="editor.close()">
            取消
          </button>
        </div>
      </form>
    </dialog>
  </template>
</template>
