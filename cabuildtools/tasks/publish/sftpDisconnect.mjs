export default function (context, args) {
	const connection = args.session.connection;
	connection.end();
}