# Personal AI Assistant
## Technical Architecture and Implementation Specification

**Version:** 1.0  
**Status:** Proposed Architecture  
**Deployment:** Self-hosted / Hybrid AI  
**Primary Backend:** Kotlin + Spring Boot  
**Frontend:** Next.js

---

# 1. Project Overview

## 1.1 Objective

Build a self-hosted, autonomous, multi-agent personal AI assistant capable of managing personal activities, supporting software development, conducting research, and assisting with engineering and design projects.

The system should operate continuously on a personal computer and remain accessible through a web application and mobile messaging interface.

The architecture should prioritize modularity, extensibility, security, and provider independence.

The application must support local and cloud-based language models without coupling its business logic to a particular AI provider.

## 1.2 Core Objectives

1. Provide a continuously available personal AI assistant.
2. Execute autonomous tasks with configurable human approval.
3. Support software development through repository-aware coding agents.
4. Track personal expenses and financial activity.
5. Manage notes, reminders, and schedules.
6. Communicate through mobile devices.
7. Generate and manipulate 2D and 3D design files.
8. Maintain persistent memory and reusable agent skills.
9. Support multiple specialized agents and dynamic agent spawning.
10. Allow future integration with additional AI models, tools, and services.

## 1.3 Non-functional Requirements

| Requirement | Target |
|---|---|
| Availability | 24/7 while host is operational |
| Deployment | Self-hosted |
| Model support | Local and cloud |
| Interface | Web and Telegram |
| Architecture | Modular monolith initially |
| Agent execution | Asynchronous |
| Memory | Persistent |
| Task scheduling | Automated |
| Security | Permission-based execution |
| Extensibility | Plugin/tool architecture |

---

# 2. System Architecture

## 2.1 High-level Architecture

The system consists of six primary layers:

1. Presentation Layer
2. Application and API Layer
3. Agent Orchestration Layer
4. AI Model Provider Layer
5. Memory and Knowledge Layer
6. Tool and Integration Layer

### Architecture Diagram

```mermaid
flowchart TB
    U[User]

    U --> WEB[Next.js Web Application]
    U --> TG[Telegram Bot]

    WEB --> API
    TG --> API

    subgraph APPLICATION["Application Layer"]
        API[Kotlin Spring Boot API]
        AUTH[Authentication]
        TASK[Task Management]
        NOTIFY[Notification Service]
    end

    API --> ORCH

    subgraph AGENTS["Agent Orchestration"]
        ORCH[Main Agent]
        PLAN[Task Planner]
        SPAWN[Agent Manager]
        EXEC[Execution Engine]

        ORCH --> PLAN
        PLAN --> SPAWN
        SPAWN --> EXEC
    end

    EXEC --> MODEL
    EXEC --> MEMORY
    EXEC --> TOOLS

    subgraph AI["AI Provider Layer"]
        MODEL[Model Router]
        LOCAL[Ollama]
        CLOUD[Cloud AI Providers]
        MODEL --> LOCAL
        MODEL --> CLOUD
    end

    subgraph STORAGE["Storage"]
        MEMORY[Memory Service]
        PG[(PostgreSQL)]
        VECTOR[(pgvector)]
        REDIS[(Redis)]
        FILES[(File Storage)]
        MEMORY --> PG
        MEMORY --> VECTOR
    end

    subgraph INTEGRATIONS["Tools and Integrations"]
        TOOLS[Tool Registry]
        GIT[Git and Coding Tools]
        FINANCE[Finance Tools]
        CALENDAR[Calendar and Notes]
        CAD[Blender / FreeCAD / OpenSCAD]
        WEBSEARCH[Web Research]
    end

    TOOLS --> GIT
    TOOLS --> FINANCE
    TOOLS --> CALENDAR
    TOOLS --> CAD
    TOOLS --> WEBSEARCH
```

## 2.2 Architectural Approach

Use a modular monolith for the primary Kotlin backend.

Avoid starting with microservices.

A modular monolith provides:
- Simpler deployment.
- Easier debugging.
- Transaction management.
- Lower infrastructure overhead.
- Clear separation of business domains.

Agent execution should be isolated from the main application process.

For example, coding agents should execute in separate Docker containers rather than directly inside the Spring Boot application.

---

# 3. Technology Stack

## 3.1 Backend

| Technology | Responsibility |
|---|---|
| Kotlin | Primary programming language |
| Spring Boot | Application framework |
| Spring Security | Authentication and authorization |
| Spring Data JPA | Relational persistence |
| Spring AI | Optional model integration abstraction |
| Spring Scheduler | Scheduled operations |
| WebSocket / SSE | Real-time communication |
| Gradle | Build management |

Use Java 21 or a compatible supported JVM version.

Spring AI can accelerate model integration, but the application should define its own provider interface to avoid framework lock-in.

## 3.2 Frontend

| Technology | Responsibility |
|---|---|
| Next.js | Web application |
| TypeScript | Type safety |
| Tailwind CSS | Styling |
| WebSocket / SSE | Streaming responses |
| React Query | API state management |

Main screens:

- Chat interface.
- Agent management.
- Task execution dashboard.
- Memory explorer.
- Skill management.
- Expense dashboard.
- Notes and calendar.
- Project workspace.
- System monitoring.

## 3.3 AI Infrastructure

| Component | Technology |
|---|---|
| Local inference | Ollama |
| Local models | Qwen, Llama, Gemma |
| Cloud inference | OpenAI and other providers |
| Model routing | Custom Kotlin service |
| Embeddings | Local or cloud embedding model |
| Vector search | pgvector |

Do not assume every local model supports the same context length, tool-calling behavior, or structured output quality.

Maintain model capability metadata in the provider registry.

## 3.4 Infrastructure

| Component | Technology |
|---|---|
| Database | PostgreSQL |
| Vector database | pgvector |
| Cache | Redis |
| Object storage | Local filesystem initially |
| Containerization | Docker |
| Container orchestration | Docker Compose |
| Remote connectivity | Tailscale |
| Monitoring | Prometheus + Grafana |
| Logging | Structured application logs |

---

# 4. AI Model Provider Architecture

## 4.1 Model Provider Abstraction

The application must not communicate directly with Ollama or a cloud provider from business services.

Create a common interface.

```kotlin
interface AIModelProvider {

    suspend fun generate(
        request: AIRequest
    ): AIResponse

    suspend fun stream(
        request: AIRequest
    ): Flow<AIStreamEvent>

    suspend fun generateWithTools(
        request: AIRequest,
        tools: List<AIToolDefinition>
    ): AIResponse
}
```

Implementations:

```text
AIModelProvider
├── OllamaProvider
├── OpenAIProvider
├── AnthropicProvider
└── FutureProvider
```

Provider selection should be handled by a ModelRouter.

## 4.2 Model Routing

Different tasks require different model capabilities.

Example routing:

| Task | Preferred Model |
|---|---|
| Simple conversation | Local model |
| Expense categorization | Local model |
| Complex coding | Strong coding model |
| Technical research | Cloud model |
| Document summarization | Local model |
| Complex planning | Strong reasoning model |
| Embeddings | Dedicated embedding model |

Model routing should consider:

- Task complexity.
- Tool-calling support.
- Context window.
- Model availability.
- Hardware capacity.
- Latency.
- API cost.
- Data sensitivity.

## 4.3 Hardware Considerations

The RTX 4060 and 32 GB system RAM provide a reasonable starting point for local inference.

However, verify the GPU's actual VRAM before selecting models.

Start with quantized models and benchmark them.

Do not attempt to run several large models concurrently without measuring memory consumption.

Implement model unloading and request queuing to manage GPU resources.

---

# 5. Agent Orchestration Architecture

## 5.1 Main Agent

The Main Agent acts as the primary entry point for user requests.

Responsibilities:

- Understand user intent.
- Identify required capabilities.
- Create execution plans.
- Select specialized agents.
- Delegate tasks.
- Collect results.
- Communicate with users.
- Maintain task state.

The Main Agent should not directly execute every operation.

It should delegate operations to specialized agents through a controlled execution interface.

## 5.2 Agent Interface

```kotlin
interface Agent {

    val id: String

    val name: String

    val capabilities: Set<String>

    suspend fun execute(
        task: AgentTask,
        context: AgentContext
    ): AgentResult
}
```

An agent should have:

- Unique identity.
- Role and description.
- Available tools.
- Model configuration.
- Memory access permissions.
- Execution limits.
- Current status.

## 5.3 Agent Registry

The Agent Registry manages available agents.

Example:

```text
AgentRegistry
├── MainAgent
├── CodingAgent
├── ResearchAgent
├── FinanceAgent
├── PersonalAgent
├── LearningAgent
├── DesignAgent
└── TestingAgent
```

Agents should be registered dynamically rather than hardcoded into the Main Agent.

## 5.4 Agent Spawning

Implement a controlled agent spawning mechanism.

Example:

```kotlin
data class AgentSpawnRequest(
    val parentAgentId: String,
    val agentType: String,
    val taskId: String,
    val instructions: String,
    val allowedTools: Set<String>,
    val timeoutSeconds: Long,
    val maxIterations: Int
)
```

Execution workflow:

1. Main Agent receives a task.
2. Planner decomposes it into subtasks.
3. Agent Manager validates the requested agents.
4. Agent Manager creates execution instances.
5. Each agent receives a restricted context.
6. Agents execute independently.
7. Results are collected.
8. Main Agent synthesizes the final response.

Important constraints:

- Maximum concurrent agents.
- Maximum execution time.
- Maximum model-token budget.
- Maximum tool calls.
- Restricted filesystem access.
- Explicit permission boundaries.

Use a task queue for agent execution rather than creating unlimited background threads.

## 5.5 Agent Communication

Use a shared task/result contract.

```kotlin
data class AgentMessage(
    val taskId: String,
    val senderAgentId: String,
    val receiverAgentId: String,
    val messageType: String,
    val payload: String
)
```

Initially, use PostgreSQL-backed task persistence and asynchronous workers.

Introduce Kafka or another message broker only when the workload justifies it.

---

# 6. Memory Architecture

Memory is one of the most important parts of the system.

Do not store all memory as a single conversation transcript.

Separate memory into distinct categories.

## 6.1 Memory Types

### Short-term memory

Contains:
- Current conversation.
- Current task.
- Agent execution context.
- Temporary reasoning artifacts.

Storage: Redis and PostgreSQL.

### Long-term memory

Contains:
- User preferences.
- Personal information explicitly provided for retention.
- Project information.
- Important decisions.
- Previous task outcomes.

Storage: PostgreSQL.

### Semantic memory

Contains:
- Technical documents.
- Notes.
- Project documentation.
- Historical conversations.
- Relevant knowledge.

Storage: PostgreSQL with pgvector.

### Procedural memory

Contains reusable workflows and skills.

Storage: Version-controlled Markdown or structured skill files.

## 6.2 Memory Processing Pipeline

```mermaid
flowchart TD
    A[Conversation or Task]
    B[Memory Extraction]
    C[Importance Evaluation]
    D[Duplicate Detection]
    E[Memory Classification]
    F[Persistence]
    G[Embedding Generation]

    A --> B
    B --> C
    C --> D
    D --> E
    E --> F
    F --> G
```

Memory should not automatically preserve every conversation.

Implement:
- Importance scoring.
- Deduplication.
- Expiration for temporary information.
- User-controlled deletion.
- Source attribution.
- Access control.

## 6.3 Memory Retrieval

When an agent receives a request:

1. Retrieve relevant user profile information.
2. Retrieve relevant project information.
3. Perform semantic similarity search.
4. Retrieve relevant skills.
5. Assemble a limited context.
6. Send the context to the model.

Use hybrid retrieval combining PostgreSQL filters and vector similarity.

Avoid sending the entire memory database to the LLM.

---

# 7. Skill Management

Skills represent reusable operational knowledge.

Example directory:

```text
skills/
├── software-development/
│   ├── kotlin-development/
│   │   └── SKILL.md
│   ├── spring-boot/
│   │   └── SKILL.md
│   └── code-review/
│       └── SKILL.md
│
├── finance/
│   ├── expense-tracking/
│   │   └── SKILL.md
│   └── monthly-budget/
│       └── SKILL.md
│
├── productivity/
│   ├── note-taking/
│   │   └── SKILL.md
│   └── scheduling/
│       └── SKILL.md
│
└── engineering/
    ├── blender/
    │   └── SKILL.md
    ├── freecad/
    │   └── SKILL.md
    └── openscad/
        └── SKILL.md
```

A skill should contain:

- Name.
- Description.
- Trigger conditions.
- Instructions.
- Required tools.
- Input schema.
- Expected output.
- Restrictions.

The Skill Manager should support:

- Create skill.
- Read skill.
- Update skill.
- Delete skill.
- Version skill.
- Assign skill to agent.
- Track skill usage.

Do not allow an agent to modify its own security policies or tool permissions through skill creation.

---

# 8. Specialized Agent Specifications

## 8.1 Coding Agent

Primary responsibility: Software development.

Capabilities:

- Repository exploration.
- Code generation.
- Code modification.
- Refactoring.
- Unit testing.
- Code review.
- Git operations.
- Technical documentation.

Tool integrations:

```text
CodingAgent
├── GitTool
├── FileSystemTool
├── TerminalTool
├── DockerTool
├── TestExecutionTool
└── CodeSearchTool
```

### Example execution

User request:

"Implement pagination for the transaction API."

Workflow:

1. Identify the repository.
2. Inspect the existing API implementation.
3. Analyze repository structure.
4. Identify relevant services and repositories.
5. Create a task branch.
6. Implement pagination.
7. Generate unit tests.
8. Execute tests.
9. Inspect the Git diff.
10. Return implementation summary.

All code execution should occur inside isolated containers.

Use separate workspaces for different coding tasks.

Do not grant unrestricted access to the host filesystem.

## 8.2 Finance Agent

Primary responsibility: Personal expense tracking.

Capabilities:

- Record expenses.
- Categorize transactions.
- Track income.
- Calculate spending.
- Monitor budgets.
- Generate monthly reports.
- Import financial statements.

Example transaction:

```json
{
  "amount": 75000,
  "currency": "IDR",
  "category": "FOOD",
  "description": "Lunch",
  "transactionDate": "2027-01-01",
  "source": "TELEGRAM"
}
```

Suggested database tables:

```text
financial_accounts
transactions
transaction_categories
budgets
financial_goals
monthly_summaries
```

The agent should calculate financial totals using SQL or application logic, not rely on LLM-generated arithmetic.

Require explicit confirmation before executing financial transfers or other external financial actions.

## 8.3 Personal Assistant Agent

Responsibilities:

- Notes.
- Reminders.
- Calendar.
- Daily summaries.
- Task management.
- Notifications.

Integrations:

- Telegram Bot API.
- Google Calendar API or local calendar storage.
- Markdown notes.
- Notification service.

Example:

"Remind me to study AWS tomorrow at 8 PM."

The agent should:

1. Extract the reminder.
2. Resolve the date and timezone.
3. Request clarification if necessary.
4. Store the reminder.
5. Schedule execution.
6. Notify through Telegram.

Use Asia/Jakarta as the default timezone.

## 8.4 Research Agent

Responsibilities:

- Search technical documentation.
- Compare technologies.
- Research engineering topics.
- Summarize documents.
- Produce reports.
- Maintain research references.

Integrations:

- Web search.
- Document reader.
- PDF extraction.
- Knowledge base.
- Citation management.

Search results should be stored with source URLs and retrieval timestamps.

## 8.5 Learning Agent

Responsibilities:

- Create learning plans.
- Track progress.
- Generate exercises.
- Evaluate answers.
- Maintain learning history.

Potential learning subjects:

- English.
- AWS.
- DevOps.
- Backend engineering.
- Robotics.
- IoT.

## 8.6 Design Agent

Responsibilities:

- 2D design generation.
- 3D model generation.
- CAD scripting.
- Model modification.
- Rendering.
- Exporting design files.

Integrations:

| Tool | Purpose |
|---|---|
| Blender | 3D modeling and rendering |
| FreeCAD | Mechanical CAD |
| OpenSCAD | Parametric modeling |
| SVG | 2D vector generation |

Use Python scripts or OpenSCAD scripts as the execution interface.

For CAD operations, generate editable source files first and then export STL, STEP, or other appropriate formats.

---

# 9. Tool Execution Architecture

Tools allow agents to interact with external systems.

Create a centralized Tool Registry.

```kotlin
interface AgentTool {

    val name: String

    val description: String

    val permission: ToolPermission

    suspend fun execute(
        input: ToolInput
    ): ToolResult
}
```

Example tools:

```text
ToolRegistry
├── GitTool
├── TerminalTool
├── FileTool
├── BrowserTool
├── ExpenseTool
├── CalendarTool
├── NoteTool
├── BlenderTool
└── OpenScadTool
```

Every tool should define:

- Input schema.
- Output schema.
- Permission level.
- Execution timeout.
- Audit logging.
- Error handling.

Use the following permission levels:

| Permission | Example |
|---|---|
| READ | Read project files |
| WRITE | Modify project files |
| EXECUTE | Run tests |
| EXTERNAL | Send external messages |
| APPROVAL_REQUIRED | Push code or deploy |

Never treat an LLM-generated tool call as inherently trusted.

Validate all arguments before execution.

---

# 10. Mobile Communication

Use Telegram as the first mobile interface.

Telegram is easier to implement than developing a complete mobile application initially.

Architecture:

```text
Telegram
    |
Telegram Bot API
    |
Telegram Adapter
    |
Spring Boot
    |
Conversation Service
    |
Main Agent
```

Features:

- Chat with the assistant.
- Submit coding tasks.
- Record expenses.
- Create reminders.
- Receive notifications.
- Check agent status.
- Approve or reject sensitive operations.

Use Telegram webhook integration when a secure public endpoint is available, or long polling for a simpler initial deployment.

For remote connectivity, use Tailscale for the web dashboard rather than exposing administrative services directly to the public internet.

---

# 11. Database Architecture

Use PostgreSQL as the primary database.

Suggested schema:

```text
users
conversations
messages

agents
agent_tasks
agent_executions
agent_messages

memories
memory_embeddings
skills
skill_versions

tools
tool_executions
tool_permissions

transactions
transaction_categories
budgets
financial_accounts

notes
reminders
calendar_events

projects
project_workspaces
audit_logs
```

## 11.1 Important Relationships

```mermaid
erDiagram
    USERS ||--o{ CONVERSATIONS : owns
    CONVERSATIONS ||--o{ MESSAGES : contains

    AGENTS ||--o{ AGENT_TASKS : executes
    AGENT_TASKS ||--o{ AGENT_EXECUTIONS : creates
    AGENT_TASKS ||--o{ AGENT_MESSAGES : produces

    USERS ||--o{ MEMORIES : owns
    AGENTS }o--o{ SKILLS : uses

    USERS ||--o{ TRANSACTIONS : owns
    USERS ||--o{ NOTES : owns
    USERS ||--o{ REMINDERS : owns

    PROJECTS ||--o{ AGENT_TASKS : relates_to
```

Store embeddings separately or in a vector-enabled memory table.

Use migrations through Flyway or Liquibase.

---

# 12. Background Processing and Scheduling

The system needs to execute tasks independently of user conversations.

Examples:

- Daily expense summaries.
- Scheduled reminders.
- Project analysis.
- Periodic memory consolidation.
- Agent health monitoring.

Recommended initial architecture:

```text
Spring Boot
├── API
├── Scheduler
├── Task Dispatcher
└── Background Workers
       |
       v
   PostgreSQL Task Queue
```

Use transactional task claiming, leases, retries and idempotency keys.

Redis can be used for transient coordination, but PostgreSQL should retain durable task state.

Introduce a dedicated message broker if agent throughput grows.

---

# 13. Security Architecture

Security is particularly important because the assistant can access code, files, personal information and external services.

## 13.1 Authentication

- Secure user authentication.
- JWT or secure session-based authentication.
- Refresh-token rotation if using JWT.
- Telegram identity verification.
- Role-based authorization.

## 13.2 Agent Isolation

Run risky agents in separate containers.

Example:

```text
Host OS
|
Docker
|
├── Backend Container
├── Ollama Container
├── Database Container
├── Redis Container
|
└── Agent Execution Containers
    ├── Coding Workspace A
    ├── Coding Workspace B
    └── CAD Workspace
```

Use:

- Non-root users.
- Restricted mounted directories.
- CPU and memory limits.
- Network restrictions.
- Execution timeouts.
- Read-only mounts where possible.

## 13.3 Human Approval

Require approval for:

- Git push.
- Production deployment.
- Deleting project files.
- Sending external messages.
- Financial transactions.
- Changing security settings.
- Accessing sensitive credentials.

## 13.4 Audit Logging

Record:

- User requests.
- Agent decisions.
- Tool calls.
- Execution results.
- Approval events.
- Errors.
- Model usage.

Never store passwords, API keys or full credentials in ordinary logs.

---

# 14. Deployment Architecture

Use Docker Compose for initial deployment.

Suggested containers:

```text
docker-compose.yml

services:
  frontend:
    # Next.js

  backend:
    # Kotlin Spring Boot

  ollama:
    # Local inference

  postgres:
    # PostgreSQL + pgvector

  redis:
    # Cache and temporary state

  worker:
    # Background execution

  prometheus:
    # Metrics

  grafana:
    # Monitoring
```

Keep model data, database data, and user files in persistent volumes.

Configure automatic container restart.

Configure NVIDIA GPU access for Ollama if the host and container runtime support it.

Avoid exposing PostgreSQL, Redis, Docker sockets or agent execution endpoints to the internet.

## 14.1 Operational Monitoring

Monitor:

- CPU usage.
- GPU utilization.
- GPU memory.
- System RAM.
- Disk space.
- Model inference latency.
- Agent execution duration.
- Failed tool calls.
- Task queue length.
- Cloud model costs.

---

# 15. Suggested Project Structure

```text
personal-ai/
│
├── apps/
│   ├── backend/
│   │   ├── src/main/kotlin/
│   │   │   └── com/personalai/
│   │   │       ├── auth/
│   │   │       ├── conversation/
│   │   │       ├── agent/
│   │   │       ├── model/
│   │   │       ├── memory/
│   │   │       ├── skill/
│   │   │       ├── tool/
│   │   │       ├── task/
│   │   │       ├── finance/
│   │   │       ├── notes/
│   │   │       ├── calendar/
│   │   │       ├── notification/
│   │   │       └── monitoring/
│   │   └── build.gradle.kts
│   │
│   ├── frontend/
│   │   ├── app/
│   │   ├── components/
│   │   ├── features/
│   │   └── lib/
│   │
│   └── agent-worker/
│       ├── coding/
│       ├── cad/
│       └── research/
│
├── infrastructure/
│   ├── docker/
│   ├── monitoring/
│   └── scripts/
│
├── skills/
│   ├── development/
│   ├── finance/
│   ├── productivity/
│   └── engineering/
│
├── workspaces/
│   ├── projects/
│   └── cad/
│
├── docs/
│   ├── architecture/
│   ├── api/
│   └── decisions/
│
└── docker-compose.yml
```

Keep the backend modular. The separate agent-worker processes should be introduced when the execution requirements demand isolation or independent scaling.

---

# 16. API Design

Suggested initial REST endpoints:

| Method | Endpoint | Responsibility |
|---|---|---|
| POST | /api/v1/chat | Send a message |
| GET | /api/v1/conversations | List conversations |
| GET | /api/v1/agents | List agents |
| POST | /api/v1/agents/tasks | Create agent task |
| GET | /api/v1/tasks/{id} | Task status |
| POST | /api/v1/tasks/{id}/approve | Approve operation |
| GET | /api/v1/memories | Search memories |
| POST | /api/v1/memories | Create memory |
| GET | /api/v1/skills | List skills |
| POST | /api/v1/expenses | Record expense |
| GET | /api/v1/expenses/summary | Expense summary |
| POST | /api/v1/notes | Create note |
| POST | /api/v1/reminders | Create reminder |

Use SSE or WebSocket for streaming model responses and real-time task updates.

---

# 17. Implementation Roadmap

## Phase 1: Foundation

- Set up Kotlin Spring Boot.
- Set up Next.js.
- Configure PostgreSQL.
- Configure Redis.
- Integrate Ollama.
- Implement model-provider abstraction.
- Build basic chat functionality.

**Deliverable:** A working web-based AI assistant.

## Phase 2: Memory

- Conversation persistence.
- User profile memory.
- Semantic memory.
- Embedding generation.
- Memory retrieval.
- Skill management.

**Deliverable:** An assistant that retains useful context between sessions.

## Phase 3: Agent Runtime

- Main Agent.
- Agent Registry.
- Task Planner.
- Tool Registry.
- Tool execution engine.
- Agent spawning.
- Task persistence.

**Deliverable:** An assistant capable of delegating and executing tasks.

## Phase 4: Mobile and Productivity

- Telegram Bot.
- Notes.
- Reminders.
- Calendar.
- Notifications.
- Expense tracking.

**Deliverable:** A usable daily personal assistant.

## Phase 5: Coding Agent

- Git integration.
- Repository indexing.
- Isolated coding workspace.
- Code generation.
- Unit testing.
- Git diff inspection.
- Approval workflow.

**Deliverable:** Remote software development assistance.

## Phase 6: Engineering Agent

- Blender scripting.
- OpenSCAD integration.
- FreeCAD integration.
- CAD file generation.
- Design previews.
- Export functionality.

**Deliverable:** An engineering design assistant.

## Phase 7: Reliability and Optimization

- Agent monitoring.
- Resource limits.
- Retry mechanisms.
- Model routing optimization.
- Security testing.
- Backup and recovery.
- Automated startup and health checks.

**Deliverable:** A stable, continuously operating personal AI environment.

---

# 18. Initial MVP Scope

Do not implement every feature in the first release.

The first release should contain:

1. Web chat.
2. Ollama integration.
3. Cloud model integration.
4. Model provider abstraction.
5. Conversation persistence.
6. Basic long-term memory.
7. Main Agent.
8. Tool calling.
9. Telegram integration.
10. Background task execution.

The first milestone should demonstrate that you can send a request from your phone, have your PC execute a task, and receive the result remotely.

Once this works reliably, expand into specialized agents.

---

# 19. Architecture Decisions

| Decision | Selected approach |
|---|---|
| Application architecture | Modular monolith |
| Primary language | Kotlin |
| Local model runtime | Ollama |
| Cloud model support | Provider abstraction |
| Agent framework | Custom orchestration |
| Memory database | PostgreSQL |
| Vector search | pgvector |
| Cache | Redis |
| Task execution | Background workers |
| Mobile communication | Telegram |
| Agent isolation | Docker |
| Remote connectivity | Tailscale |
| CAD integration | Blender / FreeCAD / OpenSCAD |

## Final architectural principle

The most important design principle is to separate the AI model, agent orchestration, business logic, memory, and tool execution.

The LLM should not directly control your entire computer.

Instead, it should propose actions through a controlled tool interface, while your Kotlin backend validates permissions, manages execution, records results, and maintains system state.

This architecture will allow the project to evolve from a personal chatbot into a sophisticated autonomous AI ecosystem without requiring a complete redesign.
