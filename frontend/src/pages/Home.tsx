import BackendStatus from '../components/BackendStatus.tsx'

export default function Home() {
  return (
    <section className="home">
      <h1>See where your money goes.</h1>
      <p className="lead">
        Send a text, a voice note or a receipt photo in chat. MoneyGuard saves the expense and shows the
        full picture here.
      </p>
      <BackendStatus />
    </section>
  )
}
