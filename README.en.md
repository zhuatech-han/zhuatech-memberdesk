[中文](README.md) | [English](README.en.md)

# MemberDesk · Store membership management

[ZhiHua Technology (Shanghai Rujing Zhihua Information Technology Co., Ltd.)](https://www.zhuatech.cn/) · v1.0.0 · Spring Boot, Vue 3 and MySQL 8.4

Issue membership cards, record prepaid purchases and reconcile points for a single store. Members can check their balance and transaction history on their phones. The interface is in Chinese.

Licensing and customization · [han@zhuatech.cn](mailto:han@zhuatech.cn) · [jack@zhuatech.cn](mailto:jack@zhuatech.cn) · WhatsApp [+86 17521234993](https://wa.me/8617521234993)

[Installation](#installation) · [Operator guide in Chinese](docs/operations.md) · [Non-commercial license](LICENSE)

![Directory](docs/images/list-1440.png)

## Member self-service

A card number and password open only that member’s account. Each receipt shows both changes and resulting balances. Frozen cards remain readable. Screenshots use synthetic records.

<img src="docs/images/member-login.png" width="230" alt="Member sign-in"> <img src="docs/images/pass-390.png" width="230" alt="Membership card"> <img src="docs/images/history-390.png" width="230" alt="Receipt">

![Desktop card](docs/images/pass-1440.png)

## Front desk

Staff issue standard cards. Managers assign Silver or Gold status and can freeze cards. Whole yuan spent earn 1, 2 or 3 points respectively. Top-ups do not earn points.

<img src="docs/images/list-390.png" width="230" alt="Mobile directory"> <img src="docs/images/detail-390.png" width="230" alt="Mobile details"> <img src="docs/images/edit-390.png" width="230" alt="Mobile editor">

![Issue card](docs/images/open.png)

![Top-up](docs/images/deposit.png)

![Purchase](docs/images/spend.png)

![Redeem points](docs/images/reward.png)

## Reconciliation

Amounts are stored as integer cents. Row locks serialize updates. A stable request ID prevents duplicate posting. A manager can reverse an entry once, using the original amounts and points. The original stays visible. The two gross totals exclude reversal entries. Net changes include them within the selected period (Shanghai time).

![Ledger totals](docs/images/ledger.png)

![Ledger entry](docs/images/receipt.png)

![Confirm reversal](docs/images/reverse.png)

![Reconciliation after correction](docs/images/corrected.png)

## Store administration

![Staff sign-in](docs/images/login.png)

![Store settings](docs/images/shop.png)

![Staff accounts](docs/images/staff.png)

![Audit log](docs/images/audit.png)

[Member details](docs/images/detail-1440.png) · [Edit member](docs/images/edit-1440.png) · [Laptop list](docs/images/list-1366.png) · [Narrow card](docs/images/pass-360.png) · [Narrow receipt](docs/images/history-360.png) · [Narrow list](docs/images/list-360.png) · [Narrow details](docs/images/detail-360.png) · [Narrow editor](docs/images/edit-360.png) · [Small phone](docs/images/pass-320.png) · [720 px](docs/images/pass-720.png) · [721 px](docs/images/pass-721.png)

## Installation

Use Node.js 24.19 and Docker Compose v2 with BuildKit. Images build Java 21, Spring Boot 4.0.7 and Vue 3.5.43. MySQL 8.4 uses a named volume and Flyway migrations.

```sh
node scripts/init-env.js
docker compose up -d --build --wait --wait-timeout 240
curl -fsS http://127.0.0.1:4346/api/health
```

Open [staff sign-in](http://127.0.0.1:4346/admin.html) as `admin` with the generated ADMIN_PASSWORD in your private .env. Change it immediately using 改密. Configure the store, create a card, then open [member sign-in](http://127.0.0.1:4346/) in a separate browser profile. Bindings are loopback-only. Use a same-origin HTTPS proxy and COOKIE_SECURE=true for other devices. Run `npm run backup` for a database dump. Restore only into a new empty database using the [guide](docs/operations.md).

The [public demo directory](https://www.sekahui.com/wap/tiyan_fuwu1_1.php) informed the card, stored value and points flows. The ledger, access rules and reversals are independent designs. Payments, refunds and reward delivery take place offline. No online checkout, inventory or cross-store settlement is included.

### Test with a fresh disposable database

```sh
npm ci --ignore-scripts
npm run verify
npx playwright install chromium
WEB_PORT=18576 node scripts/init-env.js .env.qa
docker compose -p memberdeskqa --env-file .env.qa up -d --build --wait --wait-timeout 240
MEMBER_ENV=.env.qa CHANNEL=chromium npm test
docker compose -p memberdeskqa --env-file .env.qa stop
```

## Support and terms

Include versions, steps and sanitized screenshots in [issues](https://github.com/zhuatech-han/zhuatech-memberdesk/issues). Include regression tests with contributions. Report security concerns privately to [han@zhuatech.cn](mailto:han@zhuatech.cn).

The source is available for personal study, technical research and non-commercial exchange. Commercial use, enterprise deployment and custom development require prior written authorization. Provided as is without warranty under the [ZhuaTech Non-Commercial Source License](LICENSE). [Third-party terms](vendor/README.md) remain in effect. Design process adapted from [unslop](https://github.com/heydamir/unslop) by Damir Sokolovsky (@heydamir), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).


| WeChat zhuatech | WeChat zhuatech2 |
| --- | --- |
| <img src="public/brand/wechat-zhuatech.png" width="180" alt="WeChat zhuatech"> | <img src="public/brand/wechat-zhuatech2.png" width="180" alt="WeChat zhuatech2"> |
