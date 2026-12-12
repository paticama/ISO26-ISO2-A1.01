# SESCAM Radiodiagnostics – User manual

This manual explains how to start the application and how each kind of user works with it.
It covers version 1.0.x of the web client (`sescam-client-app`) and the server (`sescam-server-app`).

**Contents**

1. [What the application does](#1-what-the-application-does)
2. [Build and start](#2-build-and-start)
3. [Getting around](#3-getting-around)
4. [Admissions staff](#4-admissions-staff)
5. [Physician](#5-physician)
6. [Radiology: radiologist and technician](#6-radiology-radiologist-and-technician)
7. [Patient](#7-patient)
8. [Administration: administrator and compliance reviewer](#8-administration-administrator-and-compliance-reviewer)
9. [A complete example, step by step](#9-a-complete-example-step-by-step)
10. [Known limitations](#10-known-limitations)
11. [Problems and solutions](#11-problems-and-solutions)

---

## 1. What the application does

The application manages the radiodiagnostics service of a hospital, from the moment a physician asks for an
examination until the patient can read the report:

1. A **physician** orders an examination (for example a brain MRI).
2. The **admissions staff** registers the patient, opens the room schedules and books a slot for the order.
3. The **radiology technician** records that the examination was done.
4. The **radiologist** writes and signs the report.
5. The **patient** sees the appointment, the report and the notifications in the patient portal.
6. The **administrator** and the **compliance reviewer** manage roles and integrations, and check the audit
   trail and the usage statistics.

It has two parts:

| Part | What it is | Address |
|---|---|---|
| Server (`sescam-server-app`) | REST API with all the business rules | http://localhost:8080 |
| Web client (`sescam-client-app`) | The web pages people use | http://localhost:8081 |

You always work in the **web client**. The server must be running too, because the client asks it for every
piece of data.

## 2. Build and start

### What you need

- JDK 21
- Maven 3.9 or newer
- Optional: GNU make (Linux, macOS, WSL, or Git Bash with make)

### With make

From the root folder of the repository:

```
make run
```

This builds every module and starts the server and the client together. Press **Ctrl+C** to stop both.

Other targets: `make build` (compile only), `make server`, `make client`, `make test`. Type `make` to list them.

### Without make

Use two terminals, both in the root folder of the repository.

1. Build and install every module (only the first time, or after changing the code):

   ```
   mvn install -DskipTests
   ```

2. Terminal 1, the server:

   ```
   cd sescam-server-app
   mvn org.springframework.boot:spring-boot-maven-plugin:3.4.0:run -Dspring-boot.run.main-class=com.sescam.radiodiagnostics.server.SescamServerApplication
   ```

3. Terminal 2, the client:

   ```
   cd sescam-client-app
   mvn org.springframework.boot:spring-boot-maven-plugin:3.4.0:run
   ```

4. Open **http://localhost:8081/** in the browser.

> The data is kept in memory. When the server stops, everything you created is lost and the application starts
> empty again (only catalogue data, such as the examination types and the clinical guidelines, is preloaded).

## 3. Getting around

![Start page](images/01-start-page.png)

Every page has the same layout:

- **Side menu (left).** Links to every page, grouped by area: Admissions, Physician, Radiology, Patient and
  Administration. The area of the current user comes first, with the label **YOUR AREA**. The page you are on is
  highlighted.
- **Top bar.** On the right you see who you are acting as (for example *adm-1 · Admissions staff*). Click it to
  change the user.
- **Page title.** Under the title there is a short explanation and, on some pages, buttons to related pages.

The **start page** shows one card per area, with the code of each use case (AAD-01, PHY-03, …).
On a small screen the side menu is hidden: open it with the **Menu** button at the top left.

### Choosing a user (demo users)

There is no login yet. Instead, you choose a **demo user**, and the server only allows what that user's role
allows. The client starts as `adm-1` (admissions staff).

![Demo user page](images/02-demo-user.png)

To change the user, click the user in the top bar (or **Change demo user** on the start page), pick a card and
press **Act as this user**.

| Demo user | Role | Area |
|---|---|---|
| `adm-1` | Admissions staff | Admissions |
| `dr-1` | Physician | Physician |
| `rad-1` | Radiologist | Radiology (reports) |
| `tech-1` | Radiology technician | Radiology (executions) |
| `staff-1` | Medical staff | Admissions (only reads the daily worklist and the schedules) |
| `admin-1` | System administrator | Administration |
| `auditor-1` | Compliance reviewer | Administration (audit trail) |

**To act as a patient:** a patient user exists once admissions has registered the patient
(see [4.1](#41-patients-aad-01)). On the demo user page, under **Other user**, type the patient id
(for example `PAT-03C1FB2C`), keep the role `PATIENT` and press **Act as this user**.

If you open a page that your role cannot use, the page shows a message such as
*Role 'ADMISSIONS_STAFF' may not manage diagnostic orders.* Change to the right user and try again.

## 4. Admissions staff

Demo user: **adm-1**.

### 4.1 Patients (AAD-01)

![Patients list](images/03-patients.png)

- **Search** by CIP, DNI, name or phone, and open a patient with **View & Edit**.
- **+ New Patient Registration** opens the registration form. Fields with `*` are required. CIP and DNI/NIE must
  be unique.

![Patient registration](images/04-patient-register.png)

After saving, you see the patient record. There you can update the data or **discharge** the patient.
The record also shows the state of the copy sent to the health record (EHR sync).

![Patient record](images/05-patient-detail.png)

### 4.2 Schedules (AAD-02)

![Schedules](images/06-schedules.png)

A schedule is the opening time of a room or machine on one day, split into slots.

1. Press **Open schedule**.
2. Fill in the room or equipment (for example `CT-ROOM-1`), the location, the modality (CT, MRI, …), the date,
   the start and end time, the slot length in minutes and the places per slot.
3. Save. The schedule is created with status **OPEN** and its slots can be booked.

From a schedule you can change it, **close** it (no more bookings) or **reopen** it.

### 4.3 Waitlist (AAD-03)

![Waitlist](images/07-waitlist.png)

Orders that have no appointment yet wait here, sorted by priority (STAT_URGENT, PREFERENTIAL, ROUTINE) and by
waiting time. For each entry you can **confirm** it, **correct the priority** or **remove** it.

### 4.4 Daily worklist (AAD-04)

![Daily worklist](images/08-worklist.png)

Choose a date (and optionally a room, modality or status) and press **Refresh worklist** to see every
appointment of that day. Update the operational status as the patient moves through the service:
SCHEDULED → ARRIVED → IN_PROGRESS → COMPLETED. Use **EXCEPTION** (with a reason) when something goes wrong.
The page only offers the next states that are allowed.

### 4.5 Book an examination (AAD-05)

![Bookings](images/09-bookings.png)

1. The table **Pending Examination Requests** lists the orders waiting for an appointment.
2. Press **Find slots** on an order and pick a date.
3. Choose one of the compatible free slots and confirm. The patient is notified.

Open a booking to see its history. From there you can **reschedule** it to another slot or **cancel** it,
always with a reason.

![Booking detail](images/10-booking-detail.png)

### 4.6 Operational reports (AAD-06)

![Operational report](images/11-operational-reports.png)

Choose the report type (workload, occupancy, waiting times, cancellations, capacity, booking outcomes or
comprehensive) and the period, optionally filtered by modality, room or location, and press
**Generate Report**. The report shows the metrics and a breakdown by modality, and can be exported as CSV or
JSON.

## 5. Physician

Demo user: **dr-1**.

### 5.1 Order a procedure (PHY-01)

![Order a procedure](images/12-order-new.png)

1. Type the patient id, choose the examination type and the priority.
2. Write the clinical indication and the clinical justification.
3. If the examination has safety constraints (for example contrast), the form lists them: read them and tick
   each one to confirm it.
4. Press **Submit order**. You get a tracking number and the order goes to the admissions waitlist.

### 5.2 Order follow-up surveillance (PHY-02)

![Follow-up surveillance](images/16-surveillance-new.png)

For patients that need the same examination repeated (for example every 6 months), create a surveillance plan:
patient, examination type, protocol, indication, justification, priority, interval and number of follow-ups.
A plan covers at most 24 months. The patient sees the planned follow-ups in the portal.

### 5.3 Track orders and execution schedules (PHY-03)

![Track orders](images/13-order-tracking.png)

**Track orders** lists the orders you prescribed, with their status. Filter by status, dates, patient, modality
or priority. Press **Open** to see the full history of an order. Until it is executed, reported or cancelled you
can change it (priority, indication) or cancel it, giving a reason.

![Order detail](images/14-order-detail.png)

**Execution schedules** shows, day by day, which rooms are open and how many places are still free.

![Execution schedules](images/15-execution-schedules.png)

### 5.4 Order metrics (PHY-06)

![Order metrics](images/17-order-metrics.png)

Waiting times, resource use and follow-up adherence of the orders you prescribed. Choose the period and filters
and press **Calculate**. The summary can be downloaded as CSV or JSON.

## 6. Radiology: radiologist and technician

### 6.1 Log a procedure execution (PHY-05, technician)

Demo user: **tech-1**.

![Log an execution](images/20-execution-new.png)

1. Choose the procedure from the list of booked examinations waiting to be done.
2. Fill in the real start and end time and the room, and tick **Informed consent verified**.
3. If contrast or radiation was used, fill in the contrast batch and volume and the dose (DLP, CTDIvol) or the
   radiotracer activity.
4. If something happened (for example an allergic reaction), add an incident with its type, severity,
   description and treatment.
5. Save. The order becomes *executed, pending report* and appears in the radiologist's worklist.

If the examination could not be finished, mark it as aborted and give the reason.

### 6.2 Diagnostic reports (PHY-04, radiologist)

Demo user: **rad-1**.

![Reports worklist](images/19-reports-worklist.png)

The worklist shows the executed examinations and the state of their report. Press **Open DICOM & Report**.

![Report editor](images/18-report-editor.png)

1. Write the findings and the conclusion.
2. Tick **Follow-up recommended** or **Critical alert** if needed.
3. **Save as Draft** to continue later, or type your signature and **finalize** to sign the report.

A signed report cannot be edited. To correct or complete it, add an **addendum**. When the report is signed,
the patient and the physician can read it.

## 7. Patient

Act as a registered patient (see [Choosing a user](#choosing-a-user-demo-users)).

### 7.1 My appointments (PAT-01)

![My appointments](images/21-my-appointments.png)

The list of your appointments. Open one to see how to prepare (for example fasting) and the actions you may take:
**confirm** it, **ask to reschedule** it or **cancel** it. Only the actions allowed for that appointment are
shown.

### 7.2 My diagnostic history (PAT-02)

![My diagnostic history](images/22-my-history.png)

Your past examinations. When the report status is **AVAILABLE**, press **View** to read the signed report.
Filter by dates or modality.

### 7.3 Notifications (PAT-03)

![Notifications](images/23-notifications.png)

Messages about your appointments and reports (for example *Diagnostic report available*). Unread messages are
marked. Open one to read it and go to the related appointment or report.

### 7.4 Follow-ups and clinical guidelines (PAT-04)

![Follow-ups](images/24-follow-ups.png)

The follow-up examinations your physician planned for you, and the clinical guideline that explains why they
are needed. If none is planned, the page says so.

### 7.5 Report an incident (PAT-05)

![Report an incident](images/25-incident-new.png)

Tell the service about a problem after an examination (for example discomfort after the contrast).
**If it is an emergency, call 112**: the page reminds you of this. Under **My incidents** you can follow the
incidents you reported.

### 7.6 Satisfaction surveys (PAT-06)

![Surveys](images/26-surveys.png)

After an examination you can answer a short satisfaction survey. Press **Answer survey**, fill in the
questionnaire and send it.

## 8. Administration: administrator and compliance reviewer

### 8.1 User roles (ADM-02, administrator)

Demo user: **admin-1**.

![User roles](images/27-user-roles.png)

Type a user account and press **Show roles** to see its roles and status. To change them, choose the new role,
press **Review change**, check the summary and confirm. Every change is recorded in the audit trail.

### 8.2 Audit trail (ADM-03, compliance reviewer)

Demo user: **auditor-1**.

![Audit trail](images/30-audit.png)

Choose a time range (at most 31 days) and optionally who did it, the action or the target, and press
**Search**. Each event can be opened with **Show**. **Export CSV** downloads the same search.

### 8.3 External integrations (ADM-04, administrator)

![Integrations](images/28-integrations.png)

The connections with other systems: electronic health record (EHR/HCE), messaging (SMS and email), RIS/PACS
(DICOM) and single sign-on. Press **Configure** to set the endpoint and the credential.
Credentials are never shown again after saving.

### 8.4 Usage statistics (ADM-05, administrator)

![Usage statistics](images/29-usage-stats.png)

Choose a report (system activity, access denials or failed operations), a period of at most 31 days that does
not end in the future, and how to group the results (day, module or action). Press **Generate**. The result
can be exported.

## 9. A complete example, step by step

This example goes through the whole service with the demo users. Start from an empty application.

| Step | User | Page | What to do |
|---|---|---|---|
| 1 | `adm-1` | Admissions → Patients | Register a patient. Write down its id (for example `PAT-03C1FB2C`). |
| 2 | `adm-1` | Admissions → Schedules | Open a schedule for `CT-ROOM-1`, modality CT, for a coming day. |
| 3 | `dr-1` | Physician → Order a procedure | Order an *Abdominal CT with contrast* for the patient. Confirm the contrast constraints. |
| 4 | `adm-1` | Admissions → Bookings | Press **Find slots** on the order, pick the day of step 2 and book a slot. |
| 5 | `tech-1` | Radiology → Log an execution | Choose the procedure and record the execution with the contrast data. |
| 6 | `rad-1` | Radiology → Diagnostic reports | Open the examination, write findings and conclusion, sign and finalize. |
| 7 | patient | Patient → My diagnostic history | Act as the patient (step 1 id, role `PATIENT`) and read the report. |
| 8 | `dr-1` | Physician → Track orders | The order now shows the status **REPORTED**. |
| 9 | `auditor-1` | Administration → Audit trail | Search today: every step above is recorded. |

## 10. Known limitations

- **No login.** Users are chosen on the demo user page (see [Choosing a user](#choosing-a-user-demo-users)).
  Single sign-on is planned but not part of 1.0.x.
- **Data in memory.** All data is lost when the server stops.
- **System configuration (UC-ADM-01)** has no page in the web client: it is only available through the server
  REST API.
- **Incidents during an examination (UC-PHY-05)** are recorded with the execution, but they are not shown in the
  patient's clinical history in 1.0.x.
- **External systems** (health record, SMS/email, PACS) are not connected: integrations start as *not configured*
  and notifications are only shown in the patient portal.

## 11. Problems and solutions

| Problem | Solution |
|---|---|
| `make server` or `make client` fails right after cloning | Run `make build` (or `mvn install -DskipTests`) first. |
| The pages show an error such as *The server cannot be reached* | Start the server (`make server`) and reload the page. |
| A page says your role may not do something | You are acting as the wrong user. Change it on the demo user page. |
| Port 8080 or 8081 is already in use | Stop the other program that uses it, or the previous run of the application. |
| A patient user is rejected | The id must be of a registered patient and the role must be `PATIENT`. |
| Everything you created disappeared | The server was restarted. Data is only kept in memory. |
