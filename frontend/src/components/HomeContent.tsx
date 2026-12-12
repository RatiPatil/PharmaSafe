import {
  ArrowUpRight,
  ClipboardList,
  FileCheck2,
  GraduationCap,
  BriefcaseBusiness,
  ArrowRight,
  ShieldCheck,
} from "lucide-react";
import "./HomeContent.css";

const steps = [
  {
    number: "01",
    title: "Capture the details",
    text: "Bring source information, case details and supporting evidence into one organised workspace.",
  },
  {
    number: "02",
    title: "Work together",
    text: "Follow assignments, document progress and keep the next step clear for your team.",
  },
  {
    number: "03",
    title: "Review with context",
    text: "Share structured evidence, receive feedback and keep a record of corrections.",
  },
  {
    number: "04",
    title: "Keep the evidence",
    text: "Access completed work, supporting documents and generated PDF reports.",
  },
];

export function HomeContent() {
  return (
    <>
      <section className="ph-home-hero" aria-labelledby="home-title">
        <div className="ph-home-copy">
          <p className="ph-kicker">PHARMACOVIGILANCE & CAREERS</p>
          <h1 id="home-title">
            Safer decisions.
            <br />
            <em>Stronger together.</em>
          </h1>
          <p className="ph-home-description">
            Learn through practical pharmacy assignments, manage college training
            and discover career opportunities in one platform.
          </p>
          <div className="ph-hero-actions">
            <a className="ph-career-link" href="#/login">
              Sign in <ArrowRight size={16}/>
            </a>
            <a className="ph-register-link" href="#/students/register">
              Register as a student <ArrowRight size={16}/>
            </a>
          </div>
          <p className="ph-login-note">College administrators and placement accounts have dedicated access below.</p>
        </div>
        <figure className="ph-home-photo">
          <img
            src="/images/safety-laboratory.webp"
            alt="Healthcare professional working among diagnostic instruments in a clinical laboratory"
            width="1400"
            height="933"
            fetchPriority="high"
          />
        </figure>
      </section>
      <section className="ph-access-section" aria-labelledby="workspace-title">
        <h2 id="workspace-title">Choose your workspace</h2>
        <div className="ph-pathways">
          {[
            { icon: GraduationCap, title: "Students & safety teams", text: "Open assignments, track learning and manage safety work.", href: "#/login", action: "User login" },
            { icon: ShieldCheck, title: "College administration", text: "Manage student access, training progress and placement credentials.", href: "#/login/college-administration", action: "College login" },
            { icon: BriefcaseBusiness, title: "Careers & placement", text: "Explore opportunities, manage recruitment and track applications.", href: "#/careers", action: "Careers portal" },
          ].map(({ icon: Icon, title, text, href, action }) => (
            <article key={title}>
              <span><Icon size={22}/></span>
              <h3>{title}</h3>
              <p>{text}</p>
              <a href={href}>{action}<ArrowUpRight size={16}/></a>
            </article>
          ))}
        </div>
      </section>
      <section className="ph-workflow" aria-labelledby="home-workflow-title">
        <div className="ph-section-heading">
          <div>
            <h2 id="home-workflow-title">How training works</h2>
          </div>
          <p>
From assignments to reviewed evidence.
          </p>
        </div>
        <ol className="ph-workflow-steps">
          {steps.map((step) => (
            <li key={step.number}>
              <span>{step.number}</span>
              <h3>{step.title}</h3>
              <p>{step.text}</p>
            </li>
          ))}
        </ol>
      </section>
      <section className="ph-purpose" aria-labelledby="home-purpose-title">
        <figure>
          <img
            src="/images/clinical-team.webp"
            alt="Healthcare professional reviewing information on a mobile device"
            width="1400"
            height="933"
            loading="lazy"
          />
          <figcaption>
            <GraduationCap size={18} /> Knowledge becomes meaningful through
            practice.
          </figcaption>
        </figure>
        <div className="ph-purpose-copy">
          <h2 id="home-purpose-title">
Practical skills for pharmacy careers
          </h2>
          <p>
Your account connects you to your authorized college or safety workspace.
          </p>
          <ul>
            <li>
              <ClipboardList size={21} />
              <div>
                <h3>For safety teams</h3>
                <p>
                  Manage assigned casework, track progress and review the
                  evidence behind each response.
                </p>
              </div>
            </li>
            <li>
              <GraduationCap size={21} />
              <div>
                <h3>For colleges and students</h3>
                <p>
                  Learn through domain-specific assignments, structured
                  submissions and feedback from your college.
                </p>
              </div>
            </li>
            <li>
              <FileCheck2 size={21} />
              <div>
                <h3>A record you can return to</h3>
                <p>
                  Keep submissions, review history and PDF reports connected to
                  the work they describe.
                </p>
              </div>
            </li>
          </ul>
        </div>
      </section>
      <section className="ph-start" aria-labelledby="home-start-title">
        <div>
          <h2 id="home-start-title">
Getting started
          </h2>
          <p>Find answers to common account and registration questions.</p>
        </div>
        <div className="ph-home-faq">
          <details>
            <summary>I already have an account. How do I sign in?</summary>
            <p>
              Use User Login at the top of this page. College administrators use the separate College Administration Login. Enter your username or official
              email and password. Students can also use their Student ID. Your
              account opens its authorised workspace automatically.
            </p>
          </details>
          <details>
            <summary>How do I register as a student?</summary>
            <p>
              Choose Student registration, select your active college and
              complete the form for all seven learning domains. Your unique
              college-based Student ID appears after successful registration.
              Copy it and keep it for signing in.
            </p>
          </details>
          <details>
            <summary>When can I start my college assignments?</summary>
            <p>
              Your College Administration reviews your registration before granting
              domain access. Sign in to track your approval status. After
              approval, open an available domain to see work assigned to you.
            </p>
          </details>
          <details>
            <summary>What if I cannot find my college?</summary>
            <p>
              Your college must be set up and active before students can
              register. Contact your college coordinator to arrange access. If
              you already have an account and forgot your password, use Forgot
              password on the login page.
            </p>
          </details>
        </div>
      </section>
    </>
  );
}
