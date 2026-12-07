# Lab: virtual threads

Module 02 (optional). `Quotes.askAll` asks many partners for a quote at the same time, one virtual
thread each, and keeps the answers in the order asked; a partner that fails is named by its position.
The Aurora asks its specialists the same way in module 15.

`Comparison` runs the same tasks, each waiting 1 s, on three executors: a pool of 100 platform
threads (`pool`), one platform thread per task (`platform`) and one virtual thread per task
(`virtual`).

```bash
./mvnw -q -ntp package -DskipTests -pl labs/virtual-threads
java -cp labs/virtual-threads/target/classes br.com.aurora.labs.virtualthreads.Comparison 2000 pool platform virtual
```

## Results (2026-12-07)

In the `dev` container, OpenJDK 25.0.4.1, 20 CPUs.

| Tasks | `pool` | `platform` | `virtual` |
|---|---|---|---|
| 2,000 | 20.0 s | 1.2 s | 1.0 s |
| 20,000 | | 4.9 s | 1.1 s |
| 100,000 | | 22.0 s | 1.5 s |
