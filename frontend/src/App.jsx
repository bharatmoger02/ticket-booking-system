import { BrowserRouter, Link, Route, Routes, useLocation, useNavigate } from 'react-router'
import Home from './pages/Home'
import Login from './pages/Login'
import Movie from './pages/Movie'
import Show from './pages/Show'
import Booking from './pages/Booking'
import Bookings from './pages/Bookings'
import CheckIn from './pages/CheckIn'
import { currentRole } from './api'
import Admin from './pages/Admin'
import Cinemas from './pages/Cinemas'
import { useState } from 'react'

function ThemeToggle() {
  const [theme, setTheme] = useState(document.documentElement.dataset.theme)
  const next = theme === 'dark' ? 'light' : 'dark'

  function toggle() {
    document.documentElement.dataset.theme = next   // CSS reacts to this
    localStorage.setItem('theme', next)             // remembered after a refresh
    setTheme(next)                                  // updates the button's text
  }

  return (
    <button className="theme" onClick={toggle} aria-label={`Switch to ${next} mode`} title={`Switch to ${next} mode`}>
      <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor"
           strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
        {next === 'dark'
          ? <path d="M21 12.8A9 9 0 1 1 11.2 3a7 7 0 0 0 9.8 9.8z" />
          : <>
              <circle cx="12" cy="12" r="4" />
              <path d="M12 2v2M12 20v2M2 12h2M20 12h2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4" />
            </>}
      </svg>
    </button>
  )
}

function Header() {
  const location = useLocation()           // re-renders on every page change, so it notices a login
  const navigate = useNavigate()
  const loggedIn = localStorage.getItem('token') !== null
  const onLoginPage = ['/login', '/register'].includes(location.pathname)

  function logOut() {
    localStorage.removeItem('token')
    navigate('/', { state: { loggedOut: true } })
  }

   return (
    <header>
      <Link to="/">Ticketbook</Link>
      <nav>
        {loggedIn && currentRole() === 'ADMIN' && <Link to="/admin">Admin</Link>}
        {loggedIn && ['STAFF', 'ADMIN'].includes(currentRole()) && <Link to="/check-in">Check in</Link>}
        {loggedIn && <Link to="/bookings">My bookings</Link>}
        <ThemeToggle />
        {loggedIn && <button onClick={logOut}>Log out</button>}
        {!loggedIn && !onLoginPage &&
          <Link to="/login" state={{ back: location.pathname + location.search }}>Log in</Link>}
      </nav>
    </header>
  )
}

export default function App() {
  return (
    <BrowserRouter>
      <Header />
      <main>
        <Routes>
          <Route path="/" element={<Home />} />
          <Route path="/movies/:movieId" element={<Movie />} />
          <Route path="/shows/:showId" element={<Show />} />
          <Route path="/login" element={<Login key="login" />} />
          <Route path="/register" element={<Login key="register" register />} />
          <Route path="/bookings/:bookingId" element={<Booking />} />
          <Route path="/bookings" element={<Bookings />} />
          <Route path="/check-in" element={<CheckIn />} />
          <Route path="/admin" element={<Admin />} />
          <Route path="/admin/cinemas" element={<Cinemas />} />
          <Route path="*" element={<p>Page not found.</p>} />
        </Routes>
      </main>
    </BrowserRouter>
  )
}