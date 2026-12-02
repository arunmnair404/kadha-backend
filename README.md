# KADHA store

A handloom saree store with a built-in server, admin panel and customer accounts.
No installs are needed beyond Node.js (version 18 or newer).

## Run it

From this folder, in PowerShell:

```powershell
$env:ADMIN_PASSWORD = "choose-a-strong-password"
node server.js
```

Then open:

- Storefront (Angular): http://localhost:3000
- Original HTML storefront: http://localhost:3000/classic/
- Admin panel: http://localhost:3000/admin

Set `ADMIN_PASSWORD` before going live. If it is not set, the admin password is `change-me-now`.

## What is in the box

- **Storefront:** home, collections (with filters, sorting and pagination), product pages with reviews, recently viewed and "you may also like", bag, checkout, accounts, order tracking, and policy pages.
- **Admin panel:** orders (update status), products (add, edit, delete, stock, photos and video links), reviews (approve or delete), customers, festive sale countdown, gift wrap price, coupon codes, delivery rates by PIN prefix, and the care, returns, shipping and FAQ pages.
- **Data:** saved in `data/db.json`, created on first run from `data/products-seed.json`.

## Still on hold

- **Payments:** orders are recorded as "awaiting payment" and nothing is charged. Connect a payment provider when you are ready.
- **Delivery rates:** the default rate is a placeholder. Enter your courier's rates in the admin panel under Sale, coupons, delivery.
- **Policy text:** the care, returns, shipping and FAQ pages say DRAFT until you replace them in the admin panel.
- **Sample data:** product names, prices and stock come from the design and are examples. Stock and photos should be updated in the admin panel.
- **Sending email:** order confirmations and abandoned-cart reminders need an email service.
- **Hosting:** to put the site online, host the folder on a Node-capable server and use your domain. Then update `robots.txt` and `sitemap.xml` with your domain.

## Java backend (Spring Boot)

The store also has a Java backend in the `backend` folder. It serves the same storefront, the admin panel and the API, and it has the same behaviour as the Node server. Use one or the other, not both at once.

Requirements: Java 17 or newer, and Maven.

```powershell
cd backend
$env:ADMIN_PASSWORD = "choose-a-strong-password"
mvn spring-boot:run
```

Or build once and run the jar:

```powershell
cd backend
mvn -DskipTests package
$env:ADMIN_PASSWORD = "choose-a-strong-password"
java -jar target\kadha-store-1.0.0.jar
```

Then open http://localhost:3000 and http://localhost:3000/admin. Data is stored in `backend/data` (an H2 database file) and is created on first run from `data/products-seed.json`.

## Email

Set these before starting the Java backend to send email:

```powershell
$env:MAIL_ENABLED = "true"
$env:MAIL_HOST = "smtp.your-provider.example"
$env:MAIL_PORT = "587"
$env:MAIL_USERNAME = "your-username"
$env:MAIL_PASSWORD = "your-password"
$env:MAIL_FROM = "orders@your-domain.example"
```

Emails sent by the store:
- **Welcome:** when a customer creates an account.
- **Order received:** when an order is placed.
- **Order status:** each time you change an order's status in the admin panel.
- **Bag reminder:** for signed-in customers who leave a bag unfinished. It is sent after `ABANDON_HOURS` hours (default 24).

Without `MAIL_ENABLED=true`, nothing is sent. The emails are kept in the admin panel's Emails tab so you can check them.

### Gmail setup

Gmail needs an **App Password**. Your normal Gmail password will not work.

1. Turn on 2-Step Verification for the Google account: https://myaccount.google.com/security
2. Create an App Password (choose "Mail" or "Other"): https://myaccount.google.com/apppasswords
3. Copy the 16-character password Google shows you. You will see it only once.

Then, in PowerShell, before starting the backend (replace the placeholders):

```powershell
$env:MAIL_ENABLED = "true"
$env:MAIL_HOST = "smtp.gmail.com"
$env:MAIL_PORT = "587"
$env:MAIL_USERNAME = "your.account@gmail.com"
$env:MAIL_PASSWORD = "xxxx xxxx xxxx xxxx"
$env:MAIL_FROM = "your.account@gmail.com"
```

Keep the App Password out of files and chat. Set it only in your terminal, or in your server's environment settings. Gmail sends from its own address, so `MAIL_FROM` should be the same Gmail address (or one you have added as a "send mail as" alias in Gmail).

Gmail limits how many emails one account can send per day. That is enough for testing and small volumes. For a busy store, switch to a transactional email service later.

## Angular storefront

The Angular version of the store is in the `angular-app` folder. The HTML version above keeps working and is unchanged.

Requirements: Node.js 20 or newer.

The backend serves the Angular storefront, so the main address is enough. For development with live reload, run the backend first (see the Java backend section), then in a second PowerShell window:

```powershell
cd angular-app
npm install
npm start
```

Open http://localhost:4200. The dev server sends `/api` requests to the backend on port 3000 (see `proxy.conf.json`).

To build the production copy that the backend serves from `angular-app/dist/kadha-web/browser`:

```powershell
cd angular-app
npm run build
```

The main storefront is now the Angular site. The HTML version runs at `/classic/`.

The Angular site covers the homepage, the catalogue (filters, search, sorting, pagination), product pages with reviews, PIN delivery check and suggestions, the bag with coupons and gift wrap, checkout, accounts, order tracking, and the policy pages. The admin panel stays as the HTML pages under `/admin`.

# Deployment setup notes are in deploy/SETUP.md
