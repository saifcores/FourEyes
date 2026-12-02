# Four eyes, ten thousand transfers

A bank that sends money cannot leave a payment in a vague “in progress” state. Every franc has to be reserved, approved by someone other than the person who entered it, and settled exactly once. This study simulates that workflow, from data entry to the payment rail, and checks whether the rules still hold when the volume goes up.

## Nobody approves their own transfer

A transfer moves through a state machine. A draft is submitted, automatic checks let it through, block it, or send it for review, and a matrix decides whether it can leave on its own or must wait for one checker, sometimes two. The terminal states are settled, failed, rejected, and cancelled. Any other transition is refused and written to an audit log.

Separation of duties is a database constraint, not a check a service might forget: the approver is never the maker, and the same person does not decide twice. An attempt to self-approve does not change the request. It leaves a trace.

Funds follow the same rhythm. A hold is placed once the checks have passed. On send, the amount is captured on a transit account. Settlement or reversal clears that account. The transit balance has to match the total of orders still open.

## A monolith that does not mix its parts

The code is one Spring Boot process, split into modules: transfer, screening, approval, ledger, and settlement. A module reaches another only through a public API or an event. One transaction changes one aggregate. Each module owns its schema, and the dashboard does not join those schemas: it reads counts that each module has already computed.

The rail is never sent the same order twice. A timeout leaves the order unknown, and reconciliation asks the rail for the status instead of sending the money again.

## What ten thousand transfers showed

A generator created ten thousand transfers, including retries with the same idempotency key, simulated checkers, and makers who tried to sign their own operations. An audit then read the database again, without trusting the generator’s counters.

The three safety indicators stayed at zero: no forbidden transition, no self-approval, no unexplained debit or reconciliation gap. Straight-through processing reached 84.9 percent, above the 80 percent target. The median time from submission to settlement, for transfers that wait for nobody, was 0.87 seconds.

The run also exposed three defects that were not business-rule failures. The user store re-hashed the password on every HTTP Basic call, and that hash used almost all of the CPU. The event-publication table was updated with no index, and the cost grew with the square of the number of events. A read of the approval queue could mix a request that was still open with the decision that had just closed it. All three are fixed. After that, the limit we observed is PostgreSQL’s durable write, and that is the choice: every step of the workflow stays a transaction.

The figures are in the [simulation report](../rapport-simulation.md).
