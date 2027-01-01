package cn.zhuatech.memberdesk;

import static cn.zhuatech.memberdesk.Rules.*;

import java.security.SecureRandom;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Book {
  final JdbcTemplate db;
  final BCryptPasswordEncoder encoder;

  Book(JdbcTemplate db, BCryptPasswordEncoder encoder) {
    this.db = db;
    this.encoder = encoder;
  }

  void audit(String who, String event, String target, String result) {
    db.update(
        "insert into audit(actor,event,target,result,created) values(?,?,?,?,?)",
        who,
        event,
        target,
        result,
        now());
  }

  static long num(Map<String, Object> row, String key) {
    return ((Number) row.get(key)).longValue();
  }

  static Map<String, Object> one(List<Map<String, Object>> rows) {
    if (rows.isEmpty()) throw new Problem(404, "记录不存在");
    return rows.getFirst();
  }

  User active(User u, boolean lock) {
    if (u == null
        || db.queryForList(
                "select id from account where id=? and revision=? and (enabled=1 or kind='member')"
                    + (lock ? " for share" : ""),
                u.id(),
                u.revision())
            .isEmpty()) throw new Problem(401, "登录已失效");
    return u;
  }

  @Transactional
  public Object command(User u, Map<String, String> data) {
    String op = field(data, "op", 16);
    u.require(!u.member() || op.equals("改密"));
    if (!op.equals("改密")) active(u, true);
    String target = "门店";
    Map<String, Object> result = new LinkedHashMap<>();
    switch (op) {
      case "门店设置" -> {
        u.require(u.admin());
        db.update(
            "update shop set title=?,address=? where id=1",
            field(data, "title", 60),
            field(data, "address", 120));
      }
      case "开卡", "添加店员" -> {
        boolean member = op.equals("开卡");
        u.require(member || u.admin());
        String login =
            member
                ? "M" + new SecureRandom().nextLong(1000000000L, 10000000000L)
                : field(data, "login", 24);
        if (!member && !login.matches("[a-z][a-z0-9_]{2,23}"))
          throw new Problem("店员账号需以小写字母开头，限小写字母、数字和下划线，长度 3–24");
        String tier = member ? tier(data, u) : null;
        db.update(
            "insert into account(login,label,passhash,kind,phone,tier,created) values(?,?,?,?,?,?,?)",
            login,
            field(data, "label", 40),
            encoder.encode(password(data.get("password"))),
            member ? "member" : "staff",
            member ? phone(data) : null,
            tier,
            now());
        target = login;
        result.put("login", login);
      }
      case "改密" -> {
        var me = one(db.queryForList("select passhash from account where id=? for update", u.id()));
        active(u, false);
        if (!encoder.matches(password(data.get("current")), me.get("passhash").toString()))
          throw new Problem("原密码不正确");
        reset(u.id(), data);
        target = u.login();
      }
      case "编辑会员", "冻结", "解冻", "停用", "启用", "重置密码" -> {
        u.require(u.admin());
        int id = id(data, "id");
        boolean staff = op.equals("停用") || op.equals("启用");
        var r =
            one(
                db.queryForList(
                    "select login,kind from account where id=? and kind<>'admin' for update", id));
        target = r.get("login").toString();
        if (op.equals("重置密码")) reset(id, data);
        else {
          u.require(r.get("kind").equals(staff ? "staff" : "member"));
          if (op.equals("编辑会员"))
            db.update(
                "update account set label=?,phone=?,tier=?,revision=revision+1 where id=?",
                field(data, "label", 40),
                phone(data),
                tier(data, u),
                id);
          else {
            int value = op.equals("启用") || op.equals("解冻") ? 1 : 0;
            if (db.update(
                    "update account set enabled=?,revision=revision+1 where id=? and enabled<>?",
                    value,
                    id,
                    value)
                == 0) throw new Problem(409, "状态已变更，请刷新");
          }
        }
      }
      case "储值", "消费", "兑换", "冲正" -> {
        return post(u, op, data);
      }
      default -> throw new Problem("未知操作");
    }
    audit(u.login(), op, target, "成功");
    result.put("ok", true);
    return result;
  }

  void reset(int id, Map<String, String> data) {
    db.update(
        "update account set passhash=?,revision=revision+1 where id=?",
        encoder.encode(password(data.get("password"))),
        id);
  }

  String tier(Map<String, String> data, User u) {
    String tier = data.getOrDefault("tier", "普通卡");
    rate(tier);
    u.require(u.admin() || tier.equals("普通卡"));
    return tier;
  }

  String phone(Map<String, String> data) {
    String v = field(data, "phone", 11);
    if (!v.matches("1[0-9]{10}")) throw new Problem("手机号应为 11 位数字");
    return v;
  }

  // The member row serializes balance changes, status changes and retries on this card.
  private Object post(User u, String op, Map<String, String> data) {
    u.require(!op.equals("冲正") || u.admin());
    int id = id(data, "id");
    String ref = field(data, "ref", 36), memo = field(data, "memo", 100);
    if (!ref.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")) throw new Problem("请求号无效");
    var card =
        one(
            db.queryForList(
                "select login,balance,points,tier,enabled+0 as usable from account where id=? and kind='member' for update",
                id));
    long delta = 0, earned = 0;
    Integer original = null;
    switch (op) {
      case "储值" -> delta = money(data.get("amount"));
      case "消费" -> {
        delta = -money(data.get("amount"));
        earned = (-delta / 100) * rate(card.get("tier").toString());
      }
      case "兑换" -> earned = -id(data, "points");
      case "冲正" -> {
        original = id(data, "original");
        var old =
            one(
                db.queryForList(
                    "select delta,earned from ledger where id=? and member=? and original is null",
                    original,
                    id));
        delta = -num(old, "delta");
        earned = -num(old, "earned");
      }
    }
    String receipt =
        "select id,member,actor,operation,memo,delta,earned,balance,points,original from ledger where request_id=?";
    var previous = db.queryForList(receipt, ref);
    if (!previous.isEmpty()) {
      var r = previous.getFirst();
      if (num(r, "member") != id
          || num(r, "actor") != u.id()
          || !op.equals(r.get("operation"))
          || !memo.equals(r.get("memo"))
          || num(r, "delta") != delta
          || (!op.equals("消费") && num(r, "earned") != earned)
          || !Objects.equals(String.valueOf(original), String.valueOf(r.get("original"))))
        throw new Problem(409, "请求号已用于其他交易");
      return r;
    }
    if (num(card, "usable") == 0) throw new Problem(409, "会员卡已冻结");
    if (original != null
        && !db.queryForList("select id from ledger where original=?", original).isEmpty())
      throw new Problem(409, "原交易已冲正");
    long balance = check(num(card, "balance") + delta, "余额"),
        points = check(num(card, "points") + earned, "积分");
    db.update("update account set balance=?,points=? where id=?", balance, points, id);
    db.update(
        "insert into ledger(member,actor,request_id,operation,memo,delta,earned,balance,points,original,created) values(?,?,?,?,?,?,?,?,?,?,?)",
        id,
        u.id(),
        ref,
        op,
        memo,
        delta,
        earned,
        balance,
        points,
        original,
        now());
    var row = db.queryForMap(receipt, ref);
    audit(u.login(), op, card.get("login") + " #" + row.get("id"), "成功");
    return row;
  }
}
