# Captured sample session

This is real output from running the application locally with an in-memory H2 database (set through the same environment variables a MySQL setup would use), a random master key and a random administrator password. The login calls, which return tokens, are left out. The long monitoring and log responses are shortened with `...`, and the strategy experiment is shown as a table summarising its JSON response. Nothing else was edited.

It shows one user storing encrypted data, another user being refused, sharing, a node outage, and the strategy experiment. It is evidence for a run on **H2 on one machine**, not a cloud deployment.

## Allocation, storage, integrity check

~~~text
$ POST /api/allocations (alice, 64 KB, BEST_FIT)
{"id":1,"owner":"alice","node":"node-1","startAddress":0,"sizeKb":64,"strategy":"BEST_FIT","label":"report","status":"ALLOCATED","hasData":false,"createdAt":"2026-12-19T00:46:42.316742806Z","freedAt":null}
[HTTP 201]

$ PUT /api/allocations/1/data (alice)
{"message":"Data encrypted, signed and stored"}
[HTTP 200]

$ GET /api/allocations/1/data (alice)
{"allocationId":1,"data":"Quarterly report: confidential"}
[HTTP 200]

$ GET /api/allocations/1/verify (alice)
{"allocationId":1,"signatureValid":true}
[HTTP 200]
~~~

## Access control

~~~text
$ GET /api/allocations/1/data (bob, not shared)
{"timestamp":"2026-12-19T00:46:42.498017920Z","status":403,"error":"Forbidden","message":"You are not allowed to read data of this memory block"}
[HTTP 403]

$ POST /api/allocations/1/permissions (alice shares read-only with bob)
{"message":"Access updated for bob"}
[HTTP 200]

$ GET /api/allocations/1/data (bob, after read grant)
{"allocationId":1,"data":"Quarterly report: confidential"}
[HTTP 200]

$ PUT /api/allocations/1/data (bob, write not granted)
{"timestamp":"2026-12-19T00:46:42.587192091Z","status":403,"error":"Forbidden","message":"You are not allowed to write data to this memory block"}
[HTTP 403]
~~~

## Monitoring

~~~text
$ GET /api/monitoring/summary
{"overall":{"totalKb":4096,"usedKb":64,"freeKb":4032,"utilizationPercent":1.56,"largestFreeBlockKb":2048,"freeBlockCount":3,"externalFragmentationPercent":49.21},"nodes":[{"name":"node-1","available":true,"memory":{"totalKb":1024,"usedKb":64,"freeKb":960,"utilizationPercent":6.25,"largestFreeBlockKb":960,"freeBlockCount":1,"externalFragmentationPercent":0.0}},{"name":"node-2","available":true,"memory":{"totalKb":2048,"usedKb":0,"freeKb":2048,"utilizationPercent":0.0,"largestFreeBlockKb":2048,"freeBlockCount":1,"externalFragmentationPercent":0.0}},{"name":"node-3",...
[HTTP 200]
~~~

The overall fragmentation figure compares the largest free block anywhere (2048 KB on node-2) with all free memory across the three nodes (4032 KB), which is why it is 49.21 % while every single node shows 0 %.

## Strategy experiment

Free holes of 30 KB (address 10), 20 KB (address 50) and 20 KB (address 80), then a 15 KB request:

| Strategy | 15 KB placed at | External fragmentation after | A following 25 KB request fits |
|---|---|---|---|
| FIRST_FIT | 10 | 63.64 % | false |
| BEST_FIT | 50 | 45.45 % | true |

## Administration and node outage

~~~text
$ PATCH /api/nodes/node-1/availability (alice, not an administrator)
{"timestamp":"2026-12-19T00:46:50.499291861Z","status":403,"error":"Forbidden","message":"Administrator rights are required"}
[HTTP 403]

$ PATCH /api/nodes/node-1/availability (administrator, take offline)
{"message":"Node node-1 is offline"}
[HTTP 200]

$ GET /api/allocations/1/data (alice, node offline)
{"timestamp":"2026-12-19T00:46:50.526505334Z","status":503,"error":"Service Unavailable","message":"Node node-1 is offline"}
[HTTP 503]

$ PATCH /api/nodes/node-1/availability (administrator, bring back online)
{"message":"Node node-1 is online"}
[HTTP 200]
~~~

## Security log (start of alice's view)

~~~text
$ GET /api/monitoring/security-log (alice)
[{"timestamp":"2026-12-19T00:46:50.497336Z","username":"alice","operation":"ACCESS_DENIED","success":false,"details":"Administrator rights required to change node availability"},{"timestamp":"2026-12-19T00:46:50.372517Z","username":"alice","operation":"LOGIN","success":true,"details":"Signed in"},{"timestamp":"2026-12-19T00:46:42.541544Z","username":"alice","operation":"GRANT_ACCESS","success":true,"details":"bob on ...
[HTTP 200]
~~~
