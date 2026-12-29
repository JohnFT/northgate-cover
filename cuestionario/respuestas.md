# Answers

Write each answer under the block with the same id. Decision first, then reasoning. Do not copy the scenario back; use its figures and constraints.

---

## Q01

_About 200 words._

My priorities would be to understand the root cause, reduce production risks, and ensure system stability before Thursday's demo.

First, I would check what changed on Monday by reviewing execution plans, Query Store, database statistics, blocking issues, CPU usage, and data growth. I would compare the performance between customers with a small number of orders and those with more than 200,000 orders.

My initial hypothesis is that the current index is not enough. I would evaluate a composite index including customer_id, status, and created_at

I would organize the team into two workstreams. Two developers would investigate the root cause, while the third would test hypotheses and possible solutions. As Technical Lead, I would supervise and actively support both workstreams, remove blockers, and communicate progress to stakeholders.

I would postpone architecture changes, database partitioning, caching, and infrastructure scaling because they increase complexity and risk without guaranteeing an immediate solution.

My goal would be to recover response times below one second through a safe and measurable solution, making decisions based on data rather than assumptions.

---

## Q02

_Write the message itself, 120-200 words._

Dear Operations Director,

I would like to inform you that since 14:10 today, 35% of document uploads have been failing. Around 900 field employees use this service, and this issue could affect Friday's payroll deadline at 17:00.

Our team is currently investigating the problem. We believe it is related to storage capacity, but we have not confirmed the cause yet.

Our next step is to confirm the cause and, if possible, apply a change that should take around one hour. At the same time, I will request additional storage capacity from the infrastructure team as a backup plan. This usually takes one business day.

I will send you another update within one hour with our progress and a better estimate of when the service will be working again.

At this moment, we cannot guarantee an exact recovery time. However, our main priority is to restore the service and protect Friday's payroll deadline.

Kind regards,
John Fonseca
Technical Lead

---

## Q03

_About 250 words._

I would keep the main business logic and relational data in the modular monolith. However, I would separate pricing rules and document generation into two microservices because they change frequently and could benefit from independent deployments and scaling. Document generation would also use asynchronous processing.

I would separate pricing rules and document generation into independent modules because they change frequently. I would also use asynchronous processing for document generation to avoid affecting API performance.

For external partners, I would use an API Gateway to manage authentication, API versioning, and rate limiting. To support 99.9% availability, I would implement load balancing, multiple application instances, monitoring, automated testing, and rollback strategies.

Considering the team size and the five-month deadline, I would accept some shared deployments and limited independent scaling for the main application.

I would discard a full microservices architecture because it would increase infrastructure costs, communication complexity, and maintenance effort. I would also avoid Kubernetes if the managed cloud platform already provides the necessary capabilities.

I would reconsider this decision if other business modules required independent scaling, deployments, or better failure isolation.

My goal would be to balance scalability, availability, development speed, and operational complexity while keeping the architecture flexible for future business needs.

---

## Q04

_About 200-250 words._

The main problems are too many responsibilities in one class and duplicated business logic, especially discount calculations, which have already caused production issues.

In Spring Boot, I would separate business logic, database operations, and external integrations. I would create a dedicated discount service and use the Strategy pattern if necessary.

In Angular, I would divide the large component into smaller components, move HTTP calls into services, and use Reactive Forms. I would also consider a Backend for Frontend (BFF) to simplify communication with the API, SSR for pages that need server-side rendering, and SSG for static pages. The Spring Boot backend would remain the single source of truth for discount calculations.

I would introduce the BFF, SSR, and SSG only if they provide clear benefits, avoiding unnecessary complexity for a small team.

Before refactoring, I would create automated tests to protect existing business rules.

I would avoid a complete rewrite, unnecessary design patterns, and microservices because the team is small.

I would change my approach if business rules became more complex or performance requirements changed.

My goal would be to reduce production errors and improve code quality through small, safe changes.

---

## Q05

_About 250 words._

First, I would work with the Product Owner and the client to define the functional and non-functional requirements.

Then, I would create an RFC that includes the proposed architecture, technical design, security requirements, risks, dependencies, and acceptance criteria.

Together with the team, I would divide the feature into smaller stories, assign story points, and prioritize them based on business value, complexity, and dependencies.

I would create a work plan with clear milestones, deadlines, and expected deliverables. I would present this plan to the client and validate the scope, priorities, and expected results before starting development.

During development, I would monitor progress, manage risks, and validate results through functional and technical tests. I would also review each milestone with the client to ensure we meet the agreed requirements and business expectations.

---

## Q06

_About 200-250 words._

First, I would review monitoring metrics, distributed traces, thread dumps, connection pools, HTTP timeouts, and response times before and after the release. Low CPU usage and increasing thread counts suggest that requests are waiting for external responses rather than performing heavy calculations.

Then, I would try to reproduce the problem in a test environment. I would compare the previous version with the current version under the same load conditions.

I would add more detailed logs, metrics, and distributed tracing to identify whether the latency comes from our application, the data-mapping layer, or the partner API.

I would organize the five developers into two workstreams: three developers investigating the root cause and two testing hypotheses and possible solutions. I would supervise and actively support both teams.

As immediate actions, I would evaluate:

- Connection and response timeouts.
- Circuit Breaker to prevent repeated calls to an unhealthy partner.
- Bulkhead pattern to isolate the external integration.
- Controlled retries to avoid increasing the load.
- Feature flags to disable the integration, if business requirements allow it.

I would postpone architecture changes, reactive programming migration, and infrastructure scaling. I would avoid a full rollback because of the regulatory requirement.

I would change my approach if the evidence showed problems in the data-mapping layer, database connections, or network infrastructure.

My goal would be to restore system stability, protect the regulatory change, and make decisions based on evidence rather than assumptions.

---

## Q07

_Write the message itself, 120-200 words._

Hi team,

I understand your concerns and agree that keeping our technology up to date is important. New framework versions can provide better performance, security, new features, and a better developer experience.

However, with the client release in three weeks, changing the state management library and upgrading Angular at the same time could introduce new defects and put our delivery at risk.

I propose focusing on critical improvements for the upcoming release. In parallel, we can create an RFC to evaluate the benefits, compatibility, risks, and migration effort. We can also create a small proof of concept to validate the new features.

After the release, we can define a work plan with clear milestones, deadlines, and an incremental migration strategy.

I appreciate your initiative. Our goal is to keep our technology updated, reduce technical debt, and improve productivity without compromising our commitments to the client.

Kind regards,
John Fonseca
Technical Lead

---

## Q08

_About 200-250 words._

I would use Angular Signals and TanStack Query, separating client state from server state.

I would use Angular Signals to manage shared client state, such as selected filters, the selected order ID, and the notification counter. I would organize the state into services by business domain.

I would use TanStack Query to manage server data, caching, synchronization, and query invalidation after mutations. This would help prevent stale data across different screens.

I would accept the initial learning curve and define clear development guidelines to help the junior developer.

I would migrate incrementally, starting with the screens that currently have synchronization problems.

I would reconsider my decision if the application required more complex state transitions, advanced debugging, or centralized event management.

My goal would be to build a scalable, consistent, and maintainable solution that supports future growth without unnecessary complexity.

---

## Q09

_About 250-300 words._

I would choose an incremental migration strategy using the Strangler Fig pattern, avoiding a complete rewrite of the monolith.

First, I would analyze the current architecture, database, stored procedures, integrations, and critical business processes.
I would create an RFC with the proposed cloud architecture, migration strategy, risks, dependencies, milestones, and deadlines.

I would organize the migration into five phases:

1. Implement monitoring, automated tests for critical business flows, and CI/CD pipelines.
2. Move the existing application to a managed cloud environment with minimal changes.
3. Stabilize the two modules that generate most production incidents.
4. Gradually modernize these modules, starting with the one that has frequent business changes.
5. Migrate the remaining components and database dependencies incrementally, validating each milestone.

I would maintain compatibility with the six integrations and define rollback strategies for each phase.

I would discard a complete rewrite, a full microservices migration, and replacing all 400 stored procedures at once because of their complexity and business risks.

I would change my plan if I discovered critical security issues, cloud compatibility problems, or strong dependencies between modules.

My goal would be to complete the migration within 12 months while respecting the downtime limit and ensuring business continuity.

---

## Q10

_About 200-250 words._

I would initially choose Cosmos DB for activity events and SQL Server for relational customer data, using a hybrid database approach.

Cosmos DB is a good candidate because event attributes vary by type, the system receives around 20 million events per month, and 95% of queries retrieve the last 50 events of a specific customer.

I would use customer_id as the partition key and index the event creation date to optimize queries. For the nightly report, I would use an incremental data synchronization process to make the required event data available in SQL Server.

Before making the final decision, I would create a proof of concept to validate performance, partition distribution, storage requirements, and monthly costs against the €2,500 budget. I would also define a data retention policy with the business.

I would accept additional complexity in data synchronization, eventual consistency, and the team's learning curve.

I would discard creating different tables for event types and avoid storing the same complete dataset in both databases without a clear business need.

I would reconsider SQL Server with JSON columns and appropriate indexes if Cosmos DB exceeded the budget or if relational queries became more frequent.

## My goal would be to balance performance, scalability, maintainability, and operational costs, making the final decision based on measurable results.

## Q11

_About 250-300 words._

I would prioritize regulatory compliance and privacy while protecting performance and controlling costs.

In Spring Boot, I would use HTTP filters, a durable message queue, and asynchronous processing to store audit records in encrypted object storage for seven years. I would implement access controls and lifecycle policies to reduce costs.

I would run load tests to validate the 300 ms latency target, data integrity, and infrastructure costs.

I would discard synchronous storage, traditional application logs, and relational databases for audit payloads because of performance, security, and cost concerns.

## I would reconsider my approach if we could not guarantee audit record delivery, meet regulatory requirements, or achieve the expected performance.

## Q12

_About 250 words._

First, I would meet with both stakeholders and the Product Owner to understand their needs and validate mandatory compliance requirements.

I would propose a conditional approval workflow:

- Orders up to 50,000 can skip manual approval if compliance allows it.
- Orders above 50,000 require two independent approvers.
- The system must ensure security, auditability, and same-day processing for eligible orders.

I would create an RFC, validate the solution with stakeholders, and define a work plan with estimates, milestones, and deadlines.

I would discard the checkbox because it could bypass mandatory compliance controls.

I would reconsider the solution if regulatory requirements changed or the new workflow did not reduce processing times.

My goal would be to balance business efficiency and regulatory compliance.

---

## Q13

_Write the note itself, 120-200 words._

**Subject: Decision Required – Partner Onboarding**

Dear Vice President of Operations,

I recommend postponing the new partner onboarding by two weeks to improve the reliability of our integration platform.

The last three releases caused four integration defects, resulting in approximately 120 hours of support. Implementing automated contract tests and deployment quality controls would require around 80 hours of development.

This investment would help reduce future support costs, prevent integration defects, and protect the experience of both partners.

Keeping the original date would meet our current business commitment but increase the risk of production incidents and additional support costs.

I request your approval to postpone the onboarding by two weeks. If the original date is mandatory, we should agree on a reduced testing scope, additional monitoring, and the acceptance of the remaining risks.

My recommendation is to prioritize long-term reliability over short-term delivery speed.

Kind regards,  
John Fonseca  
Technical Lead

---

## Q14

_About 200 words._

First, I would run profiling tests using Angular DevTools and Chrome Performance Profiler to identify the root cause. I would measure rendering times, change detection cycles, CPU usage, and WebSocket processing.

I would focus on the following improvements:

- Use OnPush to reduce unnecessary change detection.
- Implement trackBy or @for with track to optimize DOM rendering.
- Update only the orders whose status has changed.
- Review the custom pipe. If it contains business logic, I would move it to the backend. If it only formats relative time, I would keep and optimize it in Angular.

I would assign one developer to investigate the root cause and the other to test possible solutions while I actively support both.

I would validate the results through performance and regression tests before Friday.

I would postpone major architecture changes, framework upgrades, and state management migrations to reduce delivery risks.

I would reconsider my approach if profiling showed that WebSocket processing, rendering, or another operation was the main bottleneck.

## My goal would be to improve performance without introducing unnecessary complexity or putting the release at risk.

## Q15

_About 250 words._

The main conflict is between DRY (Don't Repeat Yourself), the Single Responsibility Principle, and loose coupling. Avoiding code duplication has created a strong dependency between four services, affecting their independence and stability.

First, I would analyze the shared library to identify its responsibilities, dependencies, and methods used by each service.

For the next sprint, I would focus on:

- Implementing semantic versioning and backward compatibility.
- Adding automated tests and compatibility checks to the CI/CD pipeline.
- Ensuring each service can upgrade the library independently.
- Moving service-specific business logic out of the shared library.

I would deliberately accept some code duplication when it allows services to remain independent. Sharing code is not always better than duplicating small, stable functions.

I would postpone a complete library redesign and large refactoring because the release is in three weeks.

I would reconsider my approach if the analysis showed that most methods were unrelated or that the library continued to create deployment dependencies. In that case, I would gradually divide it into smaller libraries with clear responsibilities.

## My goal would be to balance code reuse, maintainability, and service independence without putting the upcoming release at risk.

## Q16

_Write the message itself, 120-200 words._

Dear Chief of Staff,

I would like to share the results of our six-week AI pilot.

Although the team produced 30% more code submissions, the time needed to review them increased by 25%. We also identified two software errors caused by AI-generated work that was not properly checked, and our automated testing did not improve.

These results show that producing more work does not necessarily mean delivering faster.

The investment in AI should include not only licenses but also employee training. When people use AI incorrectly or do not check its results, they can create additional work, increase costs, and introduce problems that affect our customers.

I recommend encouraging AI adoption, providing proper training, and extending the pilot before making its use mandatory.

We should measure delivery times, quality, and costs to determine whether AI can provide the 40% improvement promised by the vendor.

Our goal is to save time and improve productivity without compromising the quality of our products.

Kind regards,
John Fonseca
Technical Lead
