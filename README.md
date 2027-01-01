[中文](README.md) | [English](README.en.md)

# MemberDesk · 知华会员管理系统

[知华科技（上海如静知华信息科技有限公司）](https://www.zhuatech.cn/) · v1.0.0 · Spring Boot、Vue 3、MySQL 8.4

单店前台可办理会员卡、登记储值与消费、兑换积分。店长按营业日核对余额与积分变化，会员在手机上查卡和逐笔核对流水。

**商业授权或深度定制开发请联系知华科技**　微信 `zhuatech`、`zhuatech2` · [微信二维码](#授权与联系) · [han@zhuatech.cn](mailto:han@zhuatech.cn)

[安装启动](#安装启动) · [操作手册](docs/operations.md) · [非商业许可](LICENSE)

![会员档案](docs/images/list-1440.png)

## 会员自助

凭卡号和密码登录，只可查本人记录。卡面显示门店、等级、状态、余额和积分。单笔明细同时给出变动值和交易后结余。冻结期间仍可查询。截图均来自模拟数据实测。

<img src="docs/images/member-login.png" width="230" alt="会员登录"> <img src="docs/images/pass-390.png" width="230" alt="我的会员卡"> <img src="docs/images/history-390.png" width="230" alt="单笔明细">

![桌面查卡](docs/images/pass-1440.png)

## 门店前台

店员可开普通卡，店长可调整银卡和金卡等级、冻结与解冻。消费每满一整元，普通卡积 1 分、银卡积 2 分、金卡积 3 分。储值不累计积分。

<img src="docs/images/list-390.png" width="230" alt="手机档案"> <img src="docs/images/detail-390.png" width="230" alt="手机详情"> <img src="docs/images/edit-390.png" width="230" alt="手机编辑">

![开卡](docs/images/open.png)

![储值](docs/images/deposit.png)

![消费](docs/images/spend.png)

![积分兑换](docs/images/reward.png)

## 流水对账

后台按分记账，同卡交易通过行锁串行更新，同一请求号防止重复入账。店长可按原单金额与积分全额冲正一次，保留原单及反向流水。储值和消费显示原额，余额和积分净变动包含筛选范围内的冲正。日期按北京时间计算。

![流水对账](docs/images/ledger.png)

![交易详情](docs/images/receipt.png)

![冲正确认](docs/images/reverse.png)

![冲正后对账](docs/images/corrected.png)

## 门店管理

![门店登录](docs/images/login.png)

![门店设置](docs/images/shop.png)

![店员账号](docs/images/staff.png)

![操作审计](docs/images/audit.png)

[档案详情](docs/images/detail-1440.png) · [编辑会员](docs/images/edit-1440.png) · [桌面列表](docs/images/list-1366.png) · [窄屏查卡](docs/images/pass-360.png) · [窄屏流水](docs/images/history-360.png) · [窄屏档案](docs/images/list-360.png) · [窄屏详情](docs/images/detail-360.png) · [窄屏编辑](docs/images/edit-360.png) · [小屏会员卡](docs/images/pass-320.png) · [手机临界宽度](docs/images/pass-720.png) · [平板临界宽度](docs/images/pass-721.png)

## 安装启动

准备 Node.js 24.19、Docker Compose v2 和 BuildKit。镜像内构建 Java 21、Spring Boot 4.0.7、Vue 3.5.43。MySQL 8.4 使用独立数据卷和 Flyway 迁移。

```sh
node scripts/init-env.js
docker compose up -d --build --wait --wait-timeout 240
curl -fsS http://127.0.0.1:4346/api/health
```

进入[门店登录](http://127.0.0.1:4346/admin.html)，用 admin 和本机 .env 中随机生成的 ADMIN_PASSWORD 登录并改密。设置门店、开卡后，在独立浏览器环境打开[会员查卡](http://127.0.0.1:4346/)。默认只监听本机。跨设备需配置同源 HTTPS 反向代理和 COOKIE_SECURE=true。运行 `npm run backup` 备份，恢复到独立空库的方法见[操作手册](docs/operations.md)。

参考[公开体验目录](https://www.sekahui.com/wap/tiyan_fuwu1_1.php)的会员中心、查卡、储值和积分入口。账本、权限、冲正与交互为自主设计，未进入对方后台。线下办理收退款和礼品交付，系统只登记，不含支付通道、商城库存和跨店结算。

### 独立空库回归

```sh
npm ci --ignore-scripts
npm run verify
npx playwright install chromium
WEB_PORT=18576 node scripts/init-env.js .env.qa
docker compose -p memberdeskqa --env-file .env.qa up -d --build --wait --wait-timeout 240
MEMBER_ENV=.env.qa CHANNEL=chromium npm test
docker compose -p memberdeskqa --env-file .env.qa stop
```

## 授权与联系

[问题反馈](https://github.com/zhuatech-han/zhuatech-memberdesk/issues)请附版本、复现步骤和脱敏截图。贡献代码请附回归测试。安全问题请私下联系 [han@zhuatech.cn](mailto:han@zhuatech.cn)。

源码公开、非商业使用。软件按现状提供，使用条件及免责声明见 [LICENSE](LICENSE)，第三方版权与许可见 [Wind 资源说明](vendor/README.md)。界面设计流程参考 [unslop](https://github.com/heydamir/unslop)，Damir Sokolovsky（@heydamir），[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)。

本系统由知华科技（上海如静知华信息科技有限公司）提供公开源码学习版本，主要用于个人学习、技术研究与非商业交流。未经书面授权不得商用。企业信息化建设、中小企业数字化转型、中小企业 AI 转型、私有化部署、软件外包、软件项目外包、软件实施、FDE 外包、OPC 技术支持及深度定制开发，请访问知华科技官网 <https://www.zhuatech.cn/>，或添加微信 zhuatech、zhuatech2 咨询。

**商业授权或深度定制开发请联系知华科技**

| 微信 zhuatech | 微信 zhuatech2 |
| --- | --- |
| <img src="public/brand/wechat-zhuatech.png" width="180" alt="微信 zhuatech"> | <img src="public/brand/wechat-zhuatech2.png" width="180" alt="微信 zhuatech2"> |
