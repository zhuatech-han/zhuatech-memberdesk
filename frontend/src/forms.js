const user = ["label", "phone", "tier"];
export const transactions = ["储值", "消费", "兑换", "冲正"];
export const forms = {
  开卡: [...user, "password"],
  编辑会员: user,
  冻结: [],
  解冻: [],
  储值: ["amount", "memo"],
  消费: ["amount", "memo"],
  兑换: ["points", "memo"],
  冲正: ["memo"],
  添加店员: ["login", "label", "password"],
  启用: [],
  停用: [],
  重置密码: ["password"],
  改密: ["current", "password"],
  门店设置: ["title", "address"],
};
export const labels = {
  label: "姓名",
  phone: "手机号",
  tier: "会员等级",
  amount: "金额（元）",
  memo: "业务摘要",
  points: "兑换积分",
  password: "新密码",
  login: "店员账号",
  current: "原密码",
  title: "门店名称",
  address: "门店地址",
};
const ledger = {
  operation: "业务 / 单号",
  state: "状态",
  delta: "金额变动（元）",
  earned: "积分变动",
  balance: "余额（元）",
  points: "剩余积分",
  created: "交易时间",
};
export const columns = {
  ledger: { ...ledger, label: "会员", actor: "经办人" },
  mine: ledger,
  audit: {
    event: "动作 / 编号",
    state: "结果",
    actor: "操作人",
    target: "对象",
    created: "记录时间",
  },
  staff: { label: "姓名 / 账号", state: "状态", created: "添加时间" },
  cards: {
    label: "会员 / 卡号",
    state: "状态",
    phone: "手机号",
    tier: "等级",
    balance: "余额（元）",
    points: "积分",
    created: "开卡时间",
  },
};
export const menus = {
  cards: "会员档案",
  ledger: "流水对账",
  staff: "店员账号",
  audit: "操作审计",
};
export const filters = {
  cards: ["正常", "已冻结"],
  staff: ["启用", "停用"],
  audit: ["成功", "拒绝", "失败"],
  mine: transactions,
  ledger: transactions,
};
export const cash = ["balance", "delta", "net", "spent", "deposits"];
export const numeric = [...cash, "points", "earned", "score"];
export function show(row, key) {
  const n = row[key];
  if (n == null) return "—";
  const sign = ["earned", "delta"].includes(key) && n > 0 ? "+" : "";
  if (cash.includes(key))
    return (
      sign +
      (n / 100).toLocaleString("zh-CN", {
        minimumFractionDigits: 2,
        maximumFractionDigits: 2,
      })
    );
  if (key === "created") return n.replace("T", " ").slice(0, 19);
  return sign + n;
}
