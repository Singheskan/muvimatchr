import { Link, useLocation } from "react-router";
import "./legal.css";

// TMDB's API terms require their logo plus the "not endorsed" notice; provider data comes from
// JustWatch via TMDB and must credit JustWatch. Hidden on the swipe screen, which is full-height.
export function AppFooter() {
  const { pathname } = useLocation();
  if (pathname.endsWith("/swipe")) return null;
  return (
    <footer className="app-footer">
      <a
        className="tmdb-logo"
        href="https://www.themoviedb.org/"
        target="_blank"
        rel="noreferrer noopener"
      >
        <img
          src="/tmdb-logo.svg"
          alt="The Movie Database (TMDB)"
          width="120"
          height="16"
        />
      </a>
      <p>
        This product uses the TMDB API but is not endorsed or certified by TMDB.
        Streaming availability data provided by{" "}
        <a
          href="https://www.justwatch.com/"
          target="_blank"
          rel="noreferrer noopener"
        >
          JustWatch
        </a>
        .
      </p>
      <p>
        <Link to="/legal">Imprint &amp; privacy</Link>
      </p>
    </footer>
  );
}
