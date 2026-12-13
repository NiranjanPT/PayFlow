# PayFlow improvement plan

Apply these changes in priority order so payment retries are safe, users receive clear feedback, and deployment preserves existing data.

| Priority | Change | Acceptance criteria |
| --- | --- | --- |
| 1 | Make transfer submission idempotent and move failure logging outside the payment transaction. | A retry for the same sender and payment returns the original receipt. Concurrent retries move money once. Rejected payments retain their audit record and leave balances unchanged. |
| 2 | Protect forms and credential verification. | Every form that changes server state requires a session-bound CSRF token. Repeated password and PIN failures receive a temporary HTTP 429 response with a retry time. |
| 3 | Make history and registration failures actionable. | A history export above the row limit asks the user to narrow the date range before sending a CSV. Registration reports a field error for passwords over BCrypt’s UTF-8 byte limit. |
| 4 | Make builds and database upgrades repeatable. | Setup specifies Java 25. CI tests and packages the WAR. Deployment supplies database credentials externally. Existing databases gain idempotency through a migration that preserves their rows. |

## Verification completed

- Maven passed all 65 tests, including transfer replay and concurrency, form protection (an expired form shows a fresh form instead of a 403 page), throttling, CSV limits, and registration regressions.
- The packaged WAR passed the check for excluded local database configuration.
- A disposable MySQL instance passed fresh initialization and preserved an existing transfer during the upgrade. The WAR on Tomcat passed registration, login, CSRF rejection, transfer replay, and administrator page checks.

## Deployment

Apply the appropriate initialization or upgrade scripts and supply the database configuration to Tomcat before deploying the WAR. Follow the [setup instructions](../README.md#setup).
