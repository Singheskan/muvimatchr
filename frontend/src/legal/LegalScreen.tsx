import { useEffect, useState } from "react";
import { Link } from "react-router";

interface LegalInfo {
  operatorName: string | null;
  operatorAddress: string | null;
  operatorEmail: string | null;
  hosting: string | null;
  retentionHours: number;
}

export function LegalScreen() {
  const [info, setInfo] = useState<LegalInfo | null>(null);

  useEffect(() => {
    fetch("/api/legal")
      .then((r) => (r.ok ? r.json() : null))
      .then(setInfo)
      .catch(() => setInfo(null));
  }, []);

  const days = info ? Math.round(info.retentionHours / 24) : 2;
  const operator = info?.operatorName ?? "the operator named above";

  return (
    <section className="legal">
      <p>
        <Link to="/">← Back to MuviMatchr</Link>
      </p>

      <h1>Imprint</h1>
      {info?.operatorName ? (
        <address>
          {info.operatorName}
          <br />
          {info.operatorAddress?.split(/\n|,\s*/).map((line) => (
            <span key={line}>
              {line}
              <br />
            </span>
          ))}
          {info.operatorEmail && (
            <>
              E-mail:{" "}
              <a href={`mailto:${info.operatorEmail}`}>{info.operatorEmail}</a>
            </>
          )}
        </address>
      ) : (
        <p className="legal-missing">
          The operator details have not been configured yet.
        </p>
      )}

      <h2>Privacy</h2>
      <p>
        MuviMatchr is a free, private project without ads or tracking. It uses
        no cookies and no analytics. Fonts and movie posters are served from
        this server, so your browser does not contact any other company while
        you use it.
      </p>

      <h3>What is stored</h3>
      <ul>
        <li>
          The session: its join code, the chosen region, genre and streaming
          services.
        </li>
        <li>
          For each participant: the display name you type in and a random access
          token.
        </li>
        <li>
          Your likes and passes, to find the movie everyone wants to watch.
        </li>
      </ul>
      <p>
        You do not need an account and should not use your full name as display
        name. Everything about a session is deleted automatically{" "}
        {days === 1 ? "one day" : `${days} days`} after it was created.
      </p>

      <h3>Server logs and abuse protection</h3>
      <p>
        To protect the service from abuse, the number of new sessions and joins per IP address is
        counted in memory for one hour and then discarded. MuviMatchr does not keep access logs with
        IP addresses.
      </p>

      <h3>Movie data</h3>
      <p>
        Movie details, posters and streaming availability come from The Movie
        Database (TMDB) and JustWatch. This server requests them; no data about
        you is sent to TMDB or JustWatch.
      </p>

      <h3>Legal basis and your rights</h3>
      <p>
        Data is processed to provide the service you request (Art. 6(1)(b) GDPR)
        and, for abuse protection and logs, on the basis of a legitimate
        interest in a secure service (Art. 6(1)(f) GDPR). You have the right to
        access, rectification, erasure, restriction, objection and to lodge a
        complaint with a data protection supervisory authority. Contact:{" "}
        {info?.operatorEmail ? (
          <a href={`mailto:${info.operatorEmail}`}>{info.operatorEmail}</a>
        ) : (
          operator
        )}
        .
      </p>
      {info?.hosting && (
        <>
          <h3>Hosting</h3>
          <p>{info.hosting}</p>
        </>
      )}
    </section>
  );
}
