package cn.zhuatech.memberdesk;

import static cn.zhuatech.memberdesk.Rules.*;

import jakarta.servlet.http.*;
import java.time.*;
import java.util.*;
import org.springframework.dao.*;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class Api {
  final Book book;
  final JdbcTemplate db;
  final BCryptPasswordEncoder encoder;
  final String dummy;

  Api(Book book, JdbcTemplate db, BCryptPasswordEncoder encoder) {
    this.book = book;
    this.db = db;
    this.encoder = encoder;
    dummy = encoder.encode(UUID.randomUUID().toString());
  }

  User current(HttpServletRequest r) {
    var session = r.getSession(false);
    User u = book.active(session == null ? null : (User) session.getAttribute("user"), false);
    String expected = r.getHeader("X-Account");
    if (expected != null && !expected.equals(u.login())) throw new Problem(401, "登录账号已切换");
    return u;
  }

  void header(String h) {
    if (!"1".equals(h)) throw new Problem(403, "无效请求");
  }

  @PostMapping("/login")
  Object login(
      HttpServletRequest r,
      @RequestHeader(value = "X-MemberDesk", defaultValue = "") String h,
      @RequestBody Map<String, String> data) {
    header(h);
    String login = field(data, "login", 32), pass = field(data, "password", 72);
    if (data.get("password").getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
      throw new Problem("密码长度超限");
    var users =
        db.queryForList(
            "select id,login,label,passhash,kind,revision from account where login=? and (enabled=1 or kind='member')",
            login);
    boolean valid =
        encoder.matches(
            data.get("password"),
            users.isEmpty() ? dummy : users.getFirst().get("passhash").toString());
    if (!valid || users.isEmpty() || pass.isEmpty()) {
      book.audit("访客", "登录", "账号或密码错误", "失败");
      throw new Problem(401, "账号或密码错误");
    }
    var a = users.getFirst();
    var u =
        new User(
            (int) a.get("id"),
            (String) a.get("login"),
            (String) a.get("label"),
            (String) a.get("kind"),
            (int) a.get("revision"));
    if (u.member() != "member".equals(data.get("mode"))) throw new Problem(403, "请使用对应的登录入口");
    if (r.getSession(false) != null) r.getSession().invalidate();
    r.getSession(true).setAttribute("user", u);
    book.audit(u.login(), "登录", u.kind(), "成功");
    return u;
  }

  @PostMapping("/logout")
  Object logout(
      HttpServletRequest r, @RequestHeader(value = "X-MemberDesk", defaultValue = "") String h) {
    header(h);
    if (r.getSession(false) != null) r.getSession().invalidate();
    return Map.of("ok", true);
  }

  @GetMapping("/session")
  Object session(HttpServletRequest r) {
    var u = current(r);
    return Map.of("user", u, "shop", db.queryForMap("select title,address from shop where id=1"));
  }

  @PostMapping("/command")
  Object command(
      HttpServletRequest r,
      @RequestHeader(value = "X-MemberDesk", defaultValue = "") String h,
      @RequestBody Map<String, String> data) {
    header(h);
    var u = current(r);
    try {
      Object answer = book.command(u, data);
      if ("改密".equals(data.get("op"))) r.getSession().invalidate();
      return answer;
    } catch (Problem | DataAccessException e) {
      String op = Objects.toString(data.get("op"), "");
      book.audit(
          u.login(),
          op.matches("储值|消费|冲正|兑换|冻结|解冻|开卡|编辑会员|添加店员|停用|启用|重置密码|改密|门店设置") ? op : "请求",
          Objects.toString(data.get("id"), "").matches("[0-9]{1,9}") ? "ID " + data.get("id") : "—",
          e instanceof Problem p && p.status == 403 ? "拒绝" : "失败");
      throw e;
    }
  }

  @ExceptionHandler(Problem.class)
  ResponseEntity<?> problem(Problem p) {
    return ResponseEntity.status(p.status).body(Map.of("message", p.getMessage()));
  }

  @ExceptionHandler(DuplicateKeyException.class)
  ResponseEntity<?> duplicate() {
    return ResponseEntity.status(409).body(Map.of("message", "手机号、账号或交易已存在，请核对记录"));
  }

  @ExceptionHandler(DataAccessException.class)
  ResponseEntity<?> unavailable() {
    return ResponseEntity.status(503).body(Map.of("message", "数据库繁忙，请刷新核对后重试"));
  }

  static final String CARD =
      "a.id,a.login,a.label,a.phone,a.tier,a.balance,a.points,a.created,if(a.enabled,'正常','已冻结') as state";

  @GetMapping("/page")
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public Object page(
      HttpServletRequest r,
      @RequestParam String kind,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "") String state,
      @RequestParam(defaultValue = "") String date,
      @RequestParam(defaultValue = "0") int member) {
    User u = current(r);
    u.require(
        !u.member() || kind.equals("mine") && (member == 0 || member == u.id()) && q.isEmpty());
    if (q.length() > 60 || page < 1) throw new Problem("查询条件无效");
    var out = new LinkedHashMap<String, Object>();
    var args = new ArrayList<Object>();
    String cols, from, search, filter;
    boolean ledger = false;
    switch (kind) {
      case "cards" -> {
        cols = CARD;
        from = "account a where a.kind='member'";
        search = "concat_ws(' ',a.label,a.login,a.phone)";
        filter = "if(a.enabled,'正常','已冻结')";
      }
      case "staff" -> {
        u.require(u.admin());
        cols = "a.id,a.login,a.label,a.created,if(a.enabled,'启用','停用') as state";
        from = "account a where a.kind='staff'";
        search = "concat_ws(' ',a.label,a.login)";
        filter = "if(a.enabled,'启用','停用')";
      }
      case "audit" -> {
        u.require(u.admin());
        cols = "a.id,a.event,a.actor,a.target,a.result as state,a.created";
        from = "audit a where 1=1";
        search = "concat_ws(' ',a.event,a.actor,a.target)";
        filter = "a.result";
      }
      case "mine", "ledger" -> {
        u.require(u.member() == kind.equals("mine"));
        ledger = true;
        if (u.member()) {
          member = u.id();
          out.put(
              "card", db.queryForMap("select " + CARD + " from account a where a.id=?", member));
        }
        cols =
            "a.id,m.label,m.login,a.operation,a.delta,a.earned,a.balance,a.points,a.original,a.created,if(b.id is null,'已入账','已冲正') as state,b.id as reversal"
                + (u.member() ? "" : ",a.member,a.memo,t.login as actor,a.request_id");
        from =
            "ledger a join account m on m.id=a.member join account t on t.id=a.actor left join ledger b on b.original=a.id where 1=1";
        if (member != 0) {
          from += " and a.member=?";
          args.add(member);
        }
        search = "concat_ws(' ',m.label,m.login,a.id,a.memo,t.login,a.request_id)";
        filter = "a.operation";
      }
      default -> throw new Problem("未知列表");
    }
    if (!date.isBlank()) {
      try {
        LocalDate day = LocalDate.parse(date);
        from += " and a.created>=? and a.created<?";
        args.add(day.atStartOfDay());
        args.add(day.plusDays(1).atStartOfDay());
      } catch (DateTimeException e) {
        throw new Problem("日期无效");
      }
    }
    if (kind.equals("ledger") && q.matches("(?i)M[0-9]{10}")) {
      from += " and m.login=?";
      args.add(q);
    } else if (!q.isBlank()) {
      from += " and locate(?," + search + ")>0";
      args.add(q);
    }
    if (!state.isBlank()) {
      from += " and " + filter + "=?";
      args.add(state);
    }
    String summary =
        "count(*) as total"
            + (ledger
                ? ",coalesce(sum(if(a.operation='储值',a.delta,0)),0) as deposits,coalesce(sum(if(a.operation='消费',-a.delta,0)),0) as spent,coalesce(sum(a.delta),0) as net,coalesce(sum(a.earned),0) as score"
                : "");
    var totals = db.queryForMap("select " + summary + " from " + from, args.toArray());
    long count = Book.num(totals, "total");
    page = (int) Math.min(page, Math.max(1, (count + 9) / 10));
    out.put("summary", totals);
    out.put("page", page);
    args.add((page - 1) * 10L);
    out.put(
        "rows",
        db.queryForList(
            "select " + cols + " from " + from + " order by a.id desc limit 10 offset ?",
            args.toArray()));
    return out;
  }
}
